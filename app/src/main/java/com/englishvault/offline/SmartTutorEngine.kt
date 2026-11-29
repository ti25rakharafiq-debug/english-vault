package com.englishvault.offline

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object SmartTutorEngine {

    fun askHybridTutor(prompt: String, db: EnglishLexiconDb, geminiApiKey: String): Pair<String, String> {
        val cleanKey = geminiApiKey.trim().replace("\"", "").replace("'", "")
        if (cleanKey.isNotEmpty()) {
            val (ok, resultText) = callGeminiApi(prompt, cleanKey)
            if (ok) {
                return "Google Gemini AI (Cloud)" to resultText
            } else {
                val offlineBackup = runDeterministicOfflineTutor(prompt, db)
                return "Offline Backup (Info Gemini: $resultText)" to offlineBackup
            }
        }
        return "Mesin Logika Offline (15.000+ Kata)" to runDeterministicOfflineTutor(prompt, db)
    }

    private fun callGeminiApi(prompt: String, apiKey: String): Pair<Boolean, String> {
        val models = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
        var lastError = "Gagal terhubung ke server Google"

        for (model in models) {
            try {
                val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
                val url = URL(endpoint)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 12000
                    readTimeout = 20000
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", apiKey)
                    if (apiKey.startsWith("AQ.")) {
                        setRequestProperty("Authorization", "Bearer $apiKey")
                    }
                    doOutput = true
                }

                val systemPrompt = "Kamu adalah Tutor Bahasa Inggris yang cerdas, santai, dan jelas untuk pengguna Indonesia. Jawab langsung ke inti pertanyaan pengguna dengan bahasa Indonesia yang natural, sertakan contoh kalimat bahasa Inggris beserta artinya."
                val payload = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().put("text", "$systemPrompt\n\nPertanyaan pengguna: $prompt"))
                            })
                        })
                    })
                }

                OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(payload.toString()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val raw = if (stream != null) {
                    BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }
                } else ""

                if (code in 200..299) {
                    val json = JSONObject(raw)
                    val text = json.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                    if (!text.isNullOrEmpty()) {
                        return true to text
                    }
                } else {
                    val errMsg = try {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    } catch (_: Exception) {
                        null
                    }
                    lastError = "HTTP $code${if (!errMsg.isNullOrBlank()) ": ${errMsg.take(90)}" else ""}"
                }
            } catch (e: Exception) {
                lastError = e.javaClass.simpleName + ": " + (e.message?.take(70) ?: "cek koneksi internet")
            }
        }
        return false to lastError
    }

    fun runDeterministicOfflineTutor(query: String, db: EnglishLexiconDb): String {
        val q = query.trim()
        val lower = q.lowercase(Locale.US)
        val sb = StringBuilder()

        val matchedSlang = LearningContentBank.slangList.firstOrNull {
            lower.contains(it.term.lowercase(Locale.US))
        }
        if (matchedSlang != null) {
            sb.append("📌 Istilah Slang (${matchedSlang.region} • ${matchedSlang.level}): '${matchedSlang.term}'\n")
            sb.append("• Arti: ${matchedSlang.meaning}\n")
            sb.append("• Contoh: \"${matchedSlang.exampleEn}\" (${matchedSlang.exampleId})\n")
            sb.append("• Catatan Konteks: ${matchedSlang.usageNote}\n\n")
        }

        val matchedGrammar = LearningContentBank.grammarTopics.firstOrNull { topic ->
            lower.contains(topic.title.lowercase(Locale.US)) ||
                (lower.contains("past") && topic.title.contains("Past")) ||
                (lower.contains("future") && topic.title.contains("Future")) ||
                (lower.contains("perfect") && topic.title.contains("Perfect")) ||
                (lower.contains("modal") && topic.title.contains("Modal")) ||
                ((lower.contains("in on at") || lower.contains("preposisi")) && topic.title.contains("Preposisi")) ||
                ((lower.contains("a an the") || lower.contains("artikel")) && topic.title.contains("Artikel"))
        }
        if (matchedGrammar != null) {
            sb.append("📘 Rumus Grammar — ${matchedGrammar.title} (${matchedGrammar.level}):\n")
            sb.append("• Pola: ${matchedGrammar.formula}\n")
            sb.append("• Penjelasan: ${matchedGrammar.explanation}\n")
            matchedGrammar.examples.forEach { (en, id) ->
                sb.append("  - \"$en\" → $id\n")
            }
            sb.append("\n")
        }

        val stopWords = setOf(
            "apa", "arti", "dari", "kata", "jelaskan", "penggunaan", "contoh", "kalimat",
            "bagaimana", "cara", "pakai", "bahasa", "inggris", "indonesia", "dan", "yang",
            "untuk", "tentang", "slang", "grammar", "kenapa", "mengapa", "adalah", "nya",
            "what", "is", "the", "meaning", "of", "how", "to", "use", "why"
        )
        val tokens = lower.replace(Regex("[^a-z0-9\\s'-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()
            .take(5)

        val foundEntries = mutableListOf<VocabEntry>()
        for (tok in tokens) {
            val exact = db.isValidEnglishWord(tok)
            if (exact != null) {
                foundEntries.add(exact)
            } else {
                foundEntries.addAll(db.searchDictionary(tok, 2))
            }
        }

        val uniqueEntries = foundEntries.distinctBy { it.id }.take(5)
        if (uniqueEntries.isNotEmpty()) {
            sb.append("📖 Bedah Kosakata dari Kamus (15.000+ Kata):\n")
            for (v in uniqueEntries) {
                sb.append("• ${v.english} [${v.pos} • ${v.level}] = ${v.indonesian}\n")
                sb.append("  Contoh: \"${v.exampleEn}\" (${v.exampleId})\n")
            }
            sb.append("\n")
        }

        if (sb.isEmpty()) {
            sb.append("💡 Ketik kata bahasa Inggris/Indonesia atau tempel API Key Gemini kamu (format AQ. atau AIza...) di tombol kanan atas untuk diskusi bebas dengan AI.")
        }

        return sb.toString().trim()
    }

    // EV_TRANSLATE_PATCH: terjemah dua arah offline (ID <-> EN)
    /** Arah terakhir yang dipakai translateSentenceOffline: "ID_TO_EN" atau "EN_TO_ID". */
    var lastDirection: String = "EN_TO_ID"
        private set

    private fun biIdMatches(e: VocabEntry, w: String): Boolean =
        e.indonesian.split('/', ';', ',').any { it.trim().equals(w, ignoreCase = true) }

    private fun biClean(s: String): String =
        s.substringBefore("/").substringBefore(";").substringBefore(",")
            .replace(Regex("\\s*\\([^)]*\\)"), "").trim()

    private fun biPosTag(pos: Any?): String {
        val p = (pos?.toString() ?: "").trim().lowercase()
        return when {
            p.startsWith("adj") -> "adj|"
            p.startsWith("adv") -> "adv|"
            p.startsWith("v") -> "v|"
            p.startsWith("n") -> "n|"
            else -> ""
        }
    }

    /** gloss EN -> ID: isValidEnglishWord lalu searchDictionary. Diberi penanda kelas kata ("n|rumah"). */
    private fun biGlossEnToId(db: EnglishLexiconDb): (String) -> String? = { w ->
        val word = w.trim().lowercase()
        val e = db.isValidEnglishWord(word)
            ?: db.searchDictionary(word, 6).firstOrNull { it.english.equals(word, ignoreCase = true) }
        if (e == null) null else {
            val id = biClean(e.indonesian)
            if (id.isBlank()) null else biPosTag(e.pos) + id
        }
    }

    /** gloss ID -> EN: searchDictionary (cocokkan kolom indonesian). */
    private fun biGlossIdToEn(db: EnglishLexiconDb): (String) -> String? = { w ->
        val word = w.trim().lowercase()
        val e = db.searchDictionary(word, 8).firstOrNull { biIdMatches(it, word) }
        if (e == null) null else biClean(e.english).ifBlank { null }
    }

    /** mode: "AUTO" | "ID_TO_EN" | "EN_TO_ID". Mengembalikan "ID_TO_EN" atau "EN_TO_ID". */
    fun detectDirection(input: String, db: EnglishLexiconDb, mode: String = "AUTO"): String {
        val m = mode.trim().uppercase().replace("->", "_TO_").replace("→", "_TO_").replace(" ", "")
        if (m == "ID_TO_EN" || m == "EN_TO_ID") return m
        val clean = input.trim()
        if (clean.isEmpty()) return "EN_TO_ID"

        val enScore = try { EnToIdEngine.score(clean) } catch (e: Exception) { 0.0 }
        val idScore = try { IdToEnEngine.score(clean) } catch (e: Exception) { 0.0 }
        if (kotlin.math.abs(enScore - idScore) >= 0.08) {
            return if (idScore > enScore) "ID_TO_EN" else "EN_TO_ID"
        }

        // skor mepet / rendah -> tentukan lewat kamus lokal
        val toks = clean.split(Regex("[^A-Za-z'’-]+")).filter { it.length > 1 }.take(8)
        var enHit = 0
        var idHit = 0
        for (t in toks) {
            if (db.isValidEnglishWord(t.lowercase()) != null) enHit++
            if (db.searchDictionary(t, 5).any { biIdMatches(it, t) }) idHit++
        }
        return when {
            idHit > enHit -> "ID_TO_EN"
            enHit > idHit -> "EN_TO_ID"
            else -> if (idScore > enScore) "ID_TO_EN" else "EN_TO_ID"
        }
    }

    fun translateSentenceOffline(input: String, db: EnglishLexiconDb, mode: String = "AUTO"): Pair<String, List<VocabEntry>> {
        val clean = input.trim()
        if (clean.isEmpty()) return "" to emptyList()

        val auto = mode.trim().isEmpty() || mode.trim().equals("AUTO", ignoreCase = true)
        val dir = detectDirection(clean, db, mode)
        lastDirection = dir

        val matches = db.searchDictionary(clean, 25)
        val exactMatch = matches.firstOrNull {
            val e = it.english.equals(clean, ignoreCase = true)
            val i = it.indonesian.equals(clean, ignoreCase = true)
            if (auto) (e || i) else if (dir == "EN_TO_ID") e else i
        }
        if (exactMatch != null) {
            val toId = if (auto) exactMatch.english.equals(clean, ignoreCase = true) else dir == "EN_TO_ID"
            lastDirection = if (toId) "EN_TO_ID" else "ID_TO_EN"
            val translated = if (toId) {
                "${exactMatch.indonesian} (${exactMatch.pos} • ${exactMatch.level})"
            } else {
                "${exactMatch.english} (${exactMatch.pos} • ${exactMatch.level})"
            }
            return translated to matches
        }

        val out = try {
            if (dir == "ID_TO_EN") IdToEnEngine.translate(clean, biGlossIdToEn(db))
            else EnToIdEngine.translate(clean, biGlossEnToId(db))
        } catch (e: Exception) {
            ""
        }
        val single = !clean.contains(' ')
        if (out.isNotBlank() && !(single && out.equals(clean, ignoreCase = true))) {
            return out.trim() to matches
        }

        val topFallback = matches.firstOrNull()
        val fallbackText = if (topFallback != null) {
            "Hasil terdekat: ${topFallback.english} ↔ ${topFallback.indonesian}"
        } else {
            "Kata belum ditemukan di kamus lokal."
        }
        return fallbackText to matches
    }
}
