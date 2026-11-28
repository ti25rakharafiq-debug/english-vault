package com.englishvault.offline

import kotlin.math.abs
import kotlin.random.Random

/** Pembersih kosakata dan pembuat soal. Kotlin murni, tanpa dependensi Android. */
object LessonSanitizer {
    data class Source(
        val id: Int,
        val english: String,
        val indonesian: String,
        val exampleEn: String,
        val exampleId: String
    )

    data class Draft(
        val type: Int,
        val instruction: String,
        val speechText: String,
        val speakAudioText: String,
        val correctAnswer: String,
        val explanationId: String,
        val options: List<String>,
        val vocabId: Int
    )

    private const val BLANK = "________"
    private const val DISTRACTOR_COUNT = 2
    private const val MIN_CHIPS = 2
    private const val MAX_CHIPS = 8

    private val wordRegex = Regex("[A-Za-z]+(?:['’-][A-Za-z]+)*")
    private val spaceRegex = Regex("\\s+")
    private val bracketRegex = Regex("\\([^)]*\\)|\\[[^\\]]*\\]")
    private val tripleRegex = Regex("([a-z])\\1\\1")
    private val spaceBeforeMark = Regex("\\s+([,.!?;:])")
    private val junkRegex = Regex("[{}|\\\\<>=_#@*~^]|https?://")

    // Kata berakhiran "ch" yang jamaknya memang hanya ditambah "s".
    private val plainChWords = setOf(
        "stomach", "epoch", "monarch", "matriarch", "patriarch", "oligarch",
        "anarch", "loch", "tech", "psych", "eunuch", "conch"
    )
    private val plainYWords = setOf("standby", "layby")

    private val fallbackWords = listOf(
        "house", "water", "morning", "teacher", "window",
        "market", "garden", "friend", "letter", "river"
    )

    private val fallbackMeanings = listOf(
        "rumah", "air", "jalan", "teman", "pagi",
        "buku", "meja", "sekolah", "pasar", "sungai"
    )

    private val fallbackChips = listOf(
        "sangat", "sedang", "kemarin", "bersama", "sudah", "akan",
        "belum", "juga", "hanya", "besok", "mereka", "kami"
    )

    /** Memperbaiki jamak rusak, misalnya "dresss" -> "dresses". */
    fun fixPlurals(text: String, headword: String = ""): String {
        val head = headword.trim().lowercase()
        return wordRegex.replace(text) { fixWord(it.value, head) }
    }

    private fun fixWord(word: String, head: String): String {
        val lower = word.lowercase()
        if (lower.length < 4 || !lower.endsWith("s")) return word
        val stem = word.dropLast(1)
        val stemLower = lower.dropLast(1)
        val allCaps = word.all { !it.isLetter() || it.isUpperCase() }
        val es = if (allCaps) "ES" else "es"

        if (stemLower.endsWith("ss") || stemLower.endsWith("sh") ||
            stemLower.endsWith("zz") || stemLower.endsWith("x")
        ) {
            return stem + es
        }
        // Aturan di bawah hanya berlaku jika cocok dengan kata utama soal.
        if (stemLower != head) return word
        if (stemLower.endsWith("ch") && stemLower !in plainChWords) return stem + es

        val consonantY = stemLower.length >= 3 && stemLower.endsWith("y") &&
            stemLower[stemLower.length - 2] !in "aeiou"
        if (consonantY && stemLower !in plainYWords && word.first().isLowerCase()) {
            return stem.dropLast(1) + "ies"
        }
        return word
    }

    fun cleanHeadword(english: String): String =
        fixPlurals(english.trim().replace(spaceRegex, " "))

    /** Kunci pembanding supaya "dress", "Dress", dan "dresses" dianggap satu kata. */
    fun stemKey(word: String): String {
        val w = word.trim().lowercase()
        return when {
            w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
            w.length > 3 && listOf("sses", "shes", "ches", "xes", "zzes").any { w.endsWith(it) } -> w.dropLast(2)
            w.length > 3 && w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
            else -> w
        }
    }

    fun isCleanWord(word: String): Boolean {
        if (word.length !in 2..22 || !wordRegex.matches(word)) return false
        val w = word.lowercase()
        return !tripleRegex.containsMatchIn(w) && w.any { it in "aeiouy" }
    }

    fun cleanMeaning(indonesian: String): String =
        indonesian.replace(bracketRegex, " ")
            .substringBefore(";")
            .substringBefore("/")
            .split(",")
            .map { it.trim().trim('.', ' ', '-', ':').replace(spaceRegex, " ") }
            .filter { it.isNotEmpty() && it.length <= 40 }
            .distinctBy { it.lowercase() }
            .take(4)
            .joinToString(", ")

    /** Arti singkat (maksimal 2 bagian) untuk dipakai sebagai opsi jawaban. */
    fun shortMeaning(indonesian: String): String =
        cleanMeaning(indonesian).split(", ").filter { it.isNotEmpty() }.take(2).joinToString(", ")

    private fun meaningKeys(indonesian: String): Set<String> =
        indonesian.replace(bracketRegex, " ")
            .split(";", "/", ",")
            .map { it.trim().replace(spaceRegex, " ").lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun partKeys(text: String): Set<String> =
        text.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

    /** Selisih satu huruf atau kurang dianggap hampir kembar (misal typo). */
    private fun nearDuplicate(a: String, b: String): Boolean {
        val x = a.lowercase()
        val y = b.lowercase()
        if (x == y) return true
        if (abs(x.length - y.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < x.length && j < y.length) {
            if (x[i] == y[j]) {
                i++
                j++
                continue
            }
            edits++
            if (edits > 1) return false
            when {
                x.length > y.length -> i++
                x.length < y.length -> j++
                else -> {
                    i++
                    j++
                }
            }
        }
        edits += (x.length - i) + (y.length - j)
        return edits <= 1
    }

    fun isUsable(english: String, indonesian: String): Boolean {
        if (english.contains("<") || indonesian.contains("<")) return false
        if (junkRegex.containsMatchIn(english) || junkRegex.containsMatchIn(indonesian)) return false
        val head = cleanHeadword(english)
        val meaning = cleanMeaning(indonesian)
        if (head.length !in 2..22 || meaning.isEmpty()) return false
        if (tripleRegex.containsMatchIn(meaning.lowercase())) return false
        val tokens = head.split(" ")
        if (tokens.zipWithNext().any { (a, b) -> a.equals(b, ignoreCase = true) }) return false
        return tokens.all { it.equals("a", ignoreCase = true) || it == "I" || isCleanWord(it) }
    }

    fun cleanOptionWords(words: List<String>): List<String> =
        words.map { cleanHeadword(it) }
            .filter { !it.contains(" ") && isCleanWord(it) }
            .distinctBy { stemKey(it) }

    /**
     * Opsi arti Indonesia untuk kuis: jawaban benar + pengecoh yang bersih,
     * tidak kembar, tidak bersinonim dengan jawaban, dan tidak typo.
     */
    fun meaningOptions(
        correctRaw: String,
        poolRaw: List<String>,
        distractorCount: Int = 2,
        random: Random = Random.Default
    ): List<String> {
        val correct = shortMeaning(correctRaw)
        val correctKeys = partKeys(correct) + meaningKeys(correctRaw)
        val used = mutableListOf(correct.lowercase())
        val picked = mutableListOf<String>()
        val candidates = poolRaw
            .filter { !it.contains("<") && !junkRegex.containsMatchIn(it) }
            .map { shortMeaning(it) }
            .filter { it.isNotEmpty() && it.length <= 36 && !tripleRegex.containsMatchIn(it.lowercase()) }
            .distinctBy { it.lowercase() }
            .shuffled(random) + fallbackMeanings.shuffled(random)
        for (candidate in candidates) {
            if (picked.size == distractorCount) break
            val keys = partKeys(candidate)
            if (keys.any { it in correctKeys }) continue
            if (used.any { nearDuplicate(it, candidate) }) continue
            if (picked.any { p -> partKeys(p).any { it in keys } }) continue
            picked.add(candidate)
            used.add(candidate.lowercase())
        }
        return (picked + correct).shuffled(random)
    }

    private fun tidySentence(text: String): String {
        if (text.contains("<") || junkRegex.containsMatchIn(text)) return ""
        return text.trim().replace(spaceRegex, " ").replace(spaceBeforeMark, "$1")
    }

    /**
     * Selalu menghasilkan [count] soal selama ada minimal satu kosakata layak.
     * Tipe 0 = pilih terjemahan, 1 = isi bagian kosong, 2 = susun terjemahan.
     */
    fun buildDrafts(sources: List<Source>, count: Int, random: Random = Random.Default): List<Draft> {
        val clean = sources
            .filter { isUsable(it.english, it.indonesian) }
            .map { it.copy(english = cleanHeadword(it.english)) }
            .distinctBy { stemKey(it.english) }
        if (clean.isEmpty()) return emptyList()
        val optionPool = cleanOptionWords(clean.map { it.english })
        val unused = clean.toMutableList()
        val drafts = mutableListOf<Draft>()
        for (i in 0 until count) {
            if (unused.isEmpty()) unused.addAll(clean)
            var chosen: Draft? = null
            var chosenIndex = 0
            for (index in unused.indices) {
                val source = unused[index]
                chosen = when (i % 3) {
                    1 -> blankDraft(source, clean, optionPool, random)
                    2 -> chipDraft(source, random)
                    else -> meaningDraft(source, clean, optionPool, random)
                }
                if (chosen != null) {
                    chosenIndex = index
                    break
                }
            }
            // Jika tidak ada contoh kalimat yang layak, pakai soal pilihan arti.
            drafts.add(chosen ?: meaningDraft(unused[0], clean, optionPool, random))
            unused.removeAt(chosenIndex)
        }
        return drafts
    }

    private fun options(
        answer: String,
        source: Source,
        all: List<Source>,
        optionPool: List<String>,
        random: Random
    ): List<String> {
        val meanings = meaningKeys(source.indonesian)
        val used = mutableSetOf(stemKey(answer), stemKey(source.english))
        // Sinonim dengan arti sama dilarang agar jawaban benar hanya satu.
        all.filter { other -> meaningKeys(other.indonesian).any { it in meanings } }
            .forEach { used.add(stemKey(it.english)) }

        val capital = answer.first().isUpperCase()
        val distractors = mutableListOf<String>()
        for (word in optionPool.shuffled(random) + fallbackWords.shuffled(random)) {
            if (distractors.size == DISTRACTOR_COUNT) break
            if (stemKey(word) in used) continue
            if (nearDuplicate(word, answer) || distractors.any { nearDuplicate(it, word) }) continue
            used.add(stemKey(word))
            distractors.add(
                if (capital) word.replaceFirstChar { it.uppercaseChar() }
                else word.replaceFirstChar { it.lowercaseChar() }
            )
        }
        return (distractors + answer).shuffled(random)
    }

    private fun meaningDraft(
        source: Source, all: List<Source>, optionPool: List<String>, random: Random
    ): Draft {
        val meaning = cleanMeaning(source.indonesian)
        return Draft(
            type = 0,
            instruction = "Pilih terjemahan yang benar",
            speechText = meaning,
            speakAudioText = source.english,
            correctAnswer = source.english,
            explanationId = "${source.english} = $meaning",
            options = options(source.english, source, all, optionPool, random),
            vocabId = source.id
        )
    }

    private fun blankDraft(
        source: Source, all: List<Source>, optionPool: List<String>, random: Random
    ): Draft? {
        if (source.english.contains(" ")) return null
        val sentence = tidySentence(fixPlurals(source.exampleEn, source.english))
        val tokens = wordRegex.findAll(sentence).map { it.value }.toList()
        if (tokens.size < 3) return null

        val head = source.english.lowercase()
        val headKey = stemKey(head)
        val target = tokens.firstOrNull { stemKey(it) == headKey }
            ?: tokens.firstOrNull { token ->
                val t = token.lowercase()
                t.startsWith(head) && t.removePrefix(head) in setOf("d", "ed", "ing")
            }
            ?: return null
        if (!isCleanWord(target)) return null
        val blanked = wordRegex.replace(sentence) {
            if (it.value.equals(target, ignoreCase = true)) BLANK else it.value
        }
        val explanation = tidySentence(source.exampleId)
            .ifEmpty { "$target = ${cleanMeaning(source.indonesian)}" }
        return Draft(
            type = 1,
            instruction = "Isi bagian yang kosong",
            speechText = blanked,
            speakAudioText = sentence,
            correctAnswer = target,
            explanationId = explanation,
            options = options(target, source, all, optionPool, random),
            vocabId = source.id
        )
    }

    private fun chipDraft(source: Source, random: Random): Draft? {
        val english = tidySentence(fixPlurals(source.exampleEn, source.english))
        val indonesian = tidySentence(source.exampleId)
        if (english.isEmpty() || indonesian.isEmpty()) return null
        val words = indonesian.split(" ")
            .map { word -> word.trim { !it.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
        // Kalimat tidak dipotong. Yang terlalu panjang atau berkata ganda dilewati.
        if (words.size !in MIN_CHIPS..MAX_CHIPS) return null
        val lowered = words.map { it.lowercase() }
        if (lowered.toSet().size != words.size) return null
        if (lowered.any { tripleRegex.containsMatchIn(it) }) return null

        val extras = fallbackChips.filter { it !in lowered }.shuffled(random).take(2)
        return Draft(
            type = 2,
            instruction = "Terjemahkan kalimat ini",
            speechText = english,
            speakAudioText = english,
            correctAnswer = words.joinToString(" "),
            explanationId = indonesian,
            options = (words + extras).shuffled(random),
            vocabId = source.id
        )
    }
}
