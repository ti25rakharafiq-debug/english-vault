package com.englishvault.offline

import android.content.Context
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Locale

enum class CallMood { IDLE, LISTENING, HAPPY, SHOCKED, CONFUSED, THINKING }

data class CallReply(
    val english: String,
    val indo: String,
    val followUp: String,
    val followUpIndo: String,
    val mood: CallMood,
    val feedback: String,
    val xp: Int,
    val hint: String
) {
    val spokenText: String
        get() = if (followUp.isBlank()) english else "$english $followUp"
}

/**
 * Otak percakapan Video Call Gajah.
 * Memanggil OfflineDialogueEngine.nextTurn(...) lewat refleksi (signature fleksibel) dan
 * otomatis jatuh ke logika lokal bila engine tidak ditemukan / gagal.
 */
object ElephantCallBrain {

    private const val ENGINE_CLASS = "com.englishvault.offline.OfflineDialogueEngine"

    private class Q(val en: String, val id: String, val hint: String)

    private val questions = listOf(
        Q("What did you do today?", "Apa yang kamu lakukan hari ini?", "I woke up early and I went to school."),
        Q("What is your favorite food, and why?", "Apa makanan favoritmu, dan kenapa?", "My favorite food is fried rice because it is delicious."),
        Q("Where would you like to travel next?", "Ke mana kamu ingin bepergian berikutnya?", "I would like to travel to Bali because I love the beach."),
        Q("Tell me about your best friend.", "Ceritakan tentang sahabatmu.", "My best friend is kind and funny."),
        Q("What do you usually do on weekends?", "Apa yang biasa kamu lakukan di akhir pekan?", "I usually watch movies and play games with my friends."),
        Q("Why do you want to learn English?", "Kenapa kamu ingin belajar bahasa Inggris?", "I want to learn English because I want to get a good job."),
        Q("What is your dream job?", "Apa pekerjaan impianmu?", "My dream job is to become a software engineer.")
    )

    private val praises = listOf(
        "Great job!" to "Kerja bagus!",
        "Nice! I understand you." to "Bagus! Aku paham maksudmu.",
        "Wow, that's interesting!" to "Wow, menarik sekali!",
        "Good answer!" to "Jawaban yang bagus!"
    )

    private val rude = setOf(
        "fuck", "fucking", "shit", "bitch", "asshole", "bastard", "dick", "crap", "bullshit", "wtf",
        "idiot", "stupid", "shut", "anjing", "bangsat", "goblok", "tolol", "babi", "kontol", "memek",
        "bego", "brengsek", "sialan", "bodoh"
    )

    private val idWords = setOf(
        "aku", "saya", "kamu", "tidak", "nggak", "gak", "enggak", "yang", "dan", "ini", "itu", "apa",
        "kenapa", "bagaimana", "dengan", "untuk", "sudah", "belum", "mau", "bisa", "dari", "ke", "di",
        "iya", "banget", "lagi", "makan", "pergi", "gimana", "dong", "kok", "sih", "ya", "nih"
    )

    private val enCommon = setOf(
        "i", "you", "he", "she", "it", "we", "they", "is", "am", "are", "was", "were", "be", "the", "a", "an",
        "my", "your", "his", "her", "our", "their", "and", "but", "or", "because", "so", "to", "of", "in", "on",
        "at", "for", "with", "like", "love", "want", "go", "went", "have", "has", "had", "do", "did", "not", "no",
        "yes", "hello", "hi", "good", "very", "can", "will", "would", "eat", "play", "today", "yesterday",
        "tomorrow", "friend", "name", "think", "know", "this", "that", "what", "where", "why", "how", "when",
        "who", "please", "thank", "thanks", "school", "work", "home", "food", "favorite", "weekend", "english",
        "learn", "usually", "watch", "movie", "movies", "game", "games", "job", "dream", "travel", "beach"
    )

    private val grammarRules = listOf(
        Regex("\\bi is\\b") to "Pakai \"I am\", bukan \"I is\".",
        Regex("\\b(he|she|it) (go|have|do|like|want|eat|play|live)\\b") to "Untuk he/she/it tambahkan -s/-es: \"he goes\", \"she likes\".",
        Regex("\\bi am agree\\b") to "Cukup \"I agree\" (tanpa \"am\").",
        Regex("\\ba [aeio]\\w+") to "Sebelum bunyi vokal pakai \"an\": \"an apple\", \"an egg\".",
        Regex("\\b(dont|doesnt|cant|im|ive|didnt)\\b") to "Tulis dengan apostrof: don't, doesn't, can't, I'm, I've, didn't.",
        Regex("\\bmore (better|bigger|faster|easier)\\b") to "Cukup satu pembanding: \"better\", bukan \"more better\".",
        Regex("\\b(yesterday|last night|last week)\\b.*\\b(go|eat|see|have|buy)\\b") to "Untuk kejadian lampau pakai bentuk lampau: went, ate, saw, had, bought."
    )

    private class EngineOut(
        val english: String,
        val indo: String,
        val followUp: String,
        val followUpIndo: String,
        val mood: CallMood?,
        val feedback: String,
        val xp: Int?,
        val hint: String
    )

    private val stateCache = HashMap<Class<*>, Any>()
    private var engineResolved = false
    private var engineTarget: Any? = null
    private var engineMethod: Method? = null
    private var turnCounter = 0
    private var qIndex = 0

    @Synchronized
    fun resetSession() {
        stateCache.clear()
        turnCounter = 0
        qIndex = 0
    }

    fun opening(): CallReply {
        val q = questions[0]
        return CallReply(
            "Hi there! I'm your elephant friend. Can you hear me?",
            "Halo! Aku gajah temanmu. Bisa dengar aku?",
            q.en, q.id, CallMood.HAPPY, "", 0, q.hint
        )
    }

    fun safeFallback(): CallReply = CallReply(
        "Sorry, I didn't catch that.", "Maaf, aku tidak menangkapnya.",
        "Can you say it again?", "Bisa ucapkan sekali lagi?",
        CallMood.CONFUSED, "", 0, "Coba kalimat pendek: \"I like it.\""
    )

    @Synchronized
    fun next(ctx: Context, userText: String): CallReply {
        turnCounter++
        val localMood = classify(userText)
        if (localMood != CallMood.HAPPY) return localNext(userText, localMood)
        val eng = try { callEngine(ctx, userText) } catch (_: Throwable) { null }
            ?: return localNext(userText, CallMood.HAPPY)
        val em = eng.mood
        val mood = if (em != null && em != CallMood.IDLE) em else CallMood.HAPPY
        var followUp = eng.followUp
        var followUpIndo = eng.followUpIndo
        var hint = eng.hint
        if (followUp.isBlank() && !eng.english.contains("?")) {
            qIndex++
            val nq = questions[qIndex % questions.size]
            followUp = nq.en
            followUpIndo = nq.id
            if (hint.isBlank()) hint = nq.hint
        }
        if (hint.isBlank()) hint = "Jawab 1 kalimat lengkap, misalnya: \"I like ... because ...\""
        return CallReply(
            english = eng.english,
            indo = eng.indo,
            followUp = followUp,
            followUpIndo = followUpIndo,
            mood = mood,
            feedback = eng.feedback.ifBlank { grammarTip(userText) },
            xp = eng.xp ?: (5 + minOf(wordsOf(userText).size, 10)),
            hint = hint
        )
    }

    // ------------------------------------------------------------ logika lokal

    private fun wordsOf(text: String): List<String> =
        text.lowercase(Locale.ROOT).replace('’', '\'').split(Regex("[^a-z']+")).filter { it.isNotEmpty() }

    fun classify(text: String): CallMood {
        val t = text.trim().lowercase(Locale.ROOT).replace('’', '\'')
        if (t.isEmpty()) return CallMood.CONFUSED
        val words = wordsOf(t)
        if (words.isEmpty()) return CallMood.CONFUSED
        if (words.any { it in rude }) return CallMood.SHOCKED
        if (Regex("([a-z])\\1{3,}").containsMatchIn(t)) return CallMood.SHOCKED
        val gibberish = words.count { w -> w.length >= 4 && w.none { c -> c in "aeiouy" } }
        if (gibberish > 0 && gibberish * 2 >= words.size) return CallMood.SHOCKED
        val idCount = words.count { it in idWords }
        if (idCount * 2 >= words.size) return CallMood.CONFUSED
        val enCount = words.count { it in enCommon }
        if (words.size >= 3 && enCount == 0) return CallMood.CONFUSED
        return CallMood.HAPPY
    }

    private fun grammarTip(text: String): String {
        val t = text.lowercase(Locale.ROOT).replace('’', '\'')
        for ((rx, tip) in grammarRules) {
            if (rx.containsMatchIn(t)) return tip
        }
        return if (wordsOf(t).size >= 4) "Grammar-mu sudah bagus! ✅" else ""
    }

    private fun localNext(userText: String, mood: CallMood): CallReply {
        val cur = questions[qIndex % questions.size]
        return when (mood) {
            CallMood.SHOCKED -> CallReply(
                "Whoa! That sounded very strange!", "Wah! Itu terdengar aneh sekali!",
                "Let's use kind words. " + cur.en, "Ayo pakai kata yang sopan. " + cur.id,
                CallMood.SHOCKED, "Coba ucapkan kalimat bahasa Inggris yang sopan ya.", 0, cur.hint
            )
            CallMood.CONFUSED -> CallReply(
                "Hmm? I don't understand. Can you say it in English?",
                "Hmm? Aku tidak mengerti. Bisa katakan dalam bahasa Inggris?",
                cur.en, cur.id, CallMood.CONFUSED, "", 0, cur.hint
            )
            else -> {
                qIndex++
                val nq = questions[qIndex % questions.size]
                val p = praises[turnCounter % praises.size]
                CallReply(
                    p.first, p.second, nq.en, nq.id, CallMood.HAPPY,
                    grammarTip(userText), 5 + minOf(wordsOf(userText).size, 10), nq.hint
                )
            }
        }
    }

    // --------------------------------------------------------- refleksi engine

    private fun findNextTurn(c: Class<*>): Method? {
        val all = ArrayList<Method>()
        all.addAll(c.declaredMethods)
        all.addAll(c.methods)
        return all.firstOrNull { m ->
            m.name == "nextTurn" && !m.isSynthetic && !m.isBridge &&
                m.parameterTypes.lastOrNull()?.name != "kotlin.coroutines.Continuation"
        }
    }

    private fun tryConstruct(cls: Class<*>, ctx: Context): Any? {
        return try {
            cls.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        } catch (_: Throwable) {
            try {
                cls.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
                    .newInstance(ctx.applicationContext)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun resolveEngine(ctx: Context) {
        if (engineResolved) return
        engineResolved = true
        try {
            val cls = Class.forName(ENGINE_CLASS)
            var target: Any? = try { cls.getField("INSTANCE").get(null) } catch (_: Throwable) { null }
            var m = findNextTurn(cls)
            if (m == null) {
                val comp = try { cls.getField("Companion").get(null) } catch (_: Throwable) { null }
                if (comp != null) {
                    target = comp
                    m = findNextTurn(comp.javaClass)
                }
            }
            if (m != null) {
                m.isAccessible = true
                if (!Modifier.isStatic(m.modifiers) && target == null) target = tryConstruct(cls, ctx)
            }
            engineTarget = target
            engineMethod = m
        } catch (_: Throwable) {
            engineTarget = null
            engineMethod = null
        }
    }

    private fun stateFor(t: Class<*>, ctx: Context): Any? {
        stateCache[t]?.let { return it }
        val created: Any? = try {
            when {
                t.isEnum -> t.enumConstants?.firstOrNull()
                Map::class.java.isAssignableFrom(t) -> HashMap<Any, Any>()
                Set::class.java.isAssignableFrom(t) -> HashSet<Any>()
                else -> tryConstruct(t, ctx)
            }
        } catch (_: Throwable) {
            null
        }
        if (created != null) stateCache[t] = created
        return created
    }

    private fun callEngine(ctx: Context, userText: String): EngineOut? {
        resolveEngine(ctx)
        val m = engineMethod ?: return null
        val isStatic = Modifier.isStatic(m.modifiers)
        val target = engineTarget
        if (!isStatic && target == null) return null
        val types = m.parameterTypes
        val args = arrayOfNulls<Any>(types.size)
        var strings = 0
        for (i in types.indices) {
            val t = types[i]
            args[i] = when {
                t == String::class.java -> { strings++; if (strings == 1) userText else "general" }
                t == java.lang.Integer.TYPE || t == java.lang.Integer::class.java -> turnCounter
                t == java.lang.Long.TYPE || t == java.lang.Long::class.java -> turnCounter.toLong()
                t == java.lang.Boolean.TYPE || t == java.lang.Boolean::class.java -> false
                t == java.lang.Float.TYPE || t == java.lang.Float::class.java -> 0f
                t == java.lang.Double.TYPE || t == java.lang.Double::class.java -> 0.0
                List::class.java.isAssignableFrom(t) -> ArrayList<Any>()
                t != Any::class.java && t.isInstance(ctx) -> ctx
                else -> stateFor(t, ctx)
            }
        }
        val res = m.invoke(if (isStatic) null else target, *args) ?: return null
        return parse(res)
    }

    private fun prop(r: Any, name: String): Any? {
        val cap = name.replaceFirstChar { it.uppercase() }
        val c = r.javaClass
        for (mn in arrayOf("get$cap", name, "is$cap")) {
            try { return c.getMethod(mn).invoke(r) } catch (_: Throwable) { }
        }
        try {
            val f = c.getDeclaredField(name)
            f.isAccessible = true
            return f.get(r)
        } catch (_: Throwable) { }
        return null
    }

    private fun str(r: Any, vararg names: String): String {
        for (n in names) {
            val v = prop(r, n)
            if (v is CharSequence && v.isNotBlank()) return v.toString().trim()
        }
        return ""
    }

    private fun moodOf(r: Any): CallMood? {
        for (n in arrayOf("mood", "expression", "emotion", "elephantMood", "mascotMood", "elephantExpression")) {
            val v = prop(r, n) ?: continue
            if (v is Number || v is Boolean) continue
            val s = v.toString().lowercase(Locale.ROOT)
            return when {
                s.contains("shock") || s.contains("surpris") || s.contains("kaget") || s.contains("startl") -> CallMood.SHOCKED
                s.contains("confus") || s.contains("bingung") || s.contains("puzzl") -> CallMood.CONFUSED
                s.contains("think") -> CallMood.THINKING
                s.contains("listen") || s.contains("curious") -> CallMood.LISTENING
                s.contains("happy") || s.contains("joy") || s.contains("excit") || s.contains("proud") ||
                    s.contains("cheer") || s.contains("senang") || s.contains("delight") || s.contains("smile") ||
                    s.contains("love") || s.contains("celebr") -> CallMood.HAPPY
                else -> null
            }
        }
        return null
    }

    private fun xpOf(r: Any): Int? {
        for (n in arrayOf("xp", "xpGained", "xpDelta", "xpEarned", "gainedXp", "xpAward")) {
            val v = prop(r, n)
            if (v is Number) return v.toInt()
        }
        return null
    }

    private fun parse(r: Any): EngineOut? {
        if (r is CharSequence) {
            val s = r.toString().trim()
            return if (s.isEmpty()) null else EngineOut(s, "", "", "", null, "", null, "")
        }
        val english = str(r, "reply", "replyText", "response", "responseText", "text", "message", "answer", "english", "englishReply", "botReply")
        if (english.isBlank()) return null
        return EngineOut(
            english = english,
            indo = str(r, "translation", "translationId", "indonesian", "indo", "idText", "terjemahan", "replyId"),
            followUp = str(r, "followUp", "followUpQuestion", "question", "nextQuestion"),
            followUpIndo = str(r, "followUpTranslation", "followUpId", "questionId", "questionTranslation"),
            mood = moodOf(r),
            feedback = str(r, "grammarFeedback", "grammarTip", "grammar", "feedback", "correction", "tip"),
            xp = xpOf(r),
            hint = str(r, "hint", "suggestion", "sampleAnswer", "exampleAnswer")
        )
    }
}
