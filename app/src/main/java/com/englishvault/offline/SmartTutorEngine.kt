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
        val cleanKey = geminiApiKey.trim()
        if (cleanKey.isNotEmpty()) {
            val cloudReply = callGeminiApi(prompt, cleanKey)
            if (cloudReply != null) {
                return "Gemini Cloud API" to cloudReply
            }
        }
        return "Mesin Logika Offline (3.000+ Kata)" to runDeterministicOfflineTutor(prompt, db)
    }

    private fun callGeminiApi(prompt: String, apiKey: String): String? {
        return try {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
            val url = URL(endpoint)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 14000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                doOutput = true
            }

            val systemPrompt = "Kamu adalah Tutor Bahasa Inggris ramah untuk pelajar Indonesia. Jawab singkat, jelas, terstruktur dengan contoh kalimat Inggris dan artinya dalam bahasa Indonesia."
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
            if (conn.responseCode !in 200..299) return null

            val raw = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use { it.readText() }
            val json = JSONObject(raw)
            val text = json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
            if (text.isNullOrEmpty()) null else text
        } catch (_: Exception) {
            null
        }
    }

    fun runDeterministicOfflineTutor(query: String, db: EnglishLexiconDb): String {
        val q = query.trim()
        val lower = q.lowercase(Locale.US)
        val sb = StringBuilder()

        // 1. Cek kecocokan dengan Slang US/UK/Street
        val matchedSlang = LearningContentBank.slangList.firstOrNull {
            lower.contains(it.term.lowercase(Locale.US))
        }
        if (matchedSlang != null) {
            sb.append("📌 Istilah Slang (${matchedSlang.region} • ${matchedSlang.level}): '${matchedSlang.term}'\n")
            sb.append("• Arti: ${matchedSlang.meaning}\n")
            sb.append("• Contoh: \"${matchedSlang.exampleEn}\" (${matchedSlang.exampleId})\n")
            sb.append("• Catatan Konteks: ${matchedSlang.usageNote}\n\n")
        }

        // 2. Cek kecocokan dengan Materi Tata Bahasa (Grammar)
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

        // 3. Pemeriksa Kesalahan Grammar Umum (Rule-Based Syntax Checker)
        val corrections = mutableListOf<String>()
        if (Regex("\\b(he|she|it)\\s+(don't|have|go|do|eat|work)\\b").containsMatchIn(lower)) {
            corrections.add("Subjek tunggal (he/she/it) pada Simple Present memakai doesn't / has / goes / does (tambah -s/-es).")
        }
        if (Regex("\\b(i|you|we|they)\\s+(doesn't|has|was)\\b").containsMatchIn(lower)) {
            corrections.add("Subjek I/you/we/they memakai don't / have / were (kecuali 'I was').")
        }
        if (Regex("\\ba\\s+[aeiou]\\w+").containsMatchIn(lower) && !lower.contains("a university") && !lower.contains("a user")) {
            corrections.add("Gunakan artikel 'an' sebelum kata berbunyi vokal (contoh: an apple, an hour).")
        }
        if (Regex("\\b(can|could|should|must|will|would)\\s+to\\s+\\w+").containsMatchIn(lower)) {
            corrections.add("Setelah modal verb (can/should/must/will), langsung pakai Verb-1 tanpa 'to' (contoh: 'I can go', bukan 'I can to go').")
        }
        if (Regex("\\byesterday\\b").containsMatchIn(lower) && Regex("\\b(go|eat|buy|see|come|visit|study)\\b").containsMatchIn(lower)) {
            corrections.add("Ada keterangan waktu 'yesterday' — ubah kata kerja ke bentuk lampau Verb-2 (went, ate, bought, saw, came, visited, studied).")
        }
        if (corrections.isNotEmpty()) {
            sb.append("🛠️ Koreksi & Analisis Kalimat:\n")
            corrections.forEach { sb.append("• $it\n") }
            sb.append("\n")
        }

        // 4. Cari Kata Kunci di Database Kamus 3.000++ Kata
        val stopWords = setOf("apa", "arti", "dari", "kata", "jelaskan", "penggunaan", "contoh", "kalimat", "bagaimana", "cara", "pakai", "bahasa", "inggris", "indonesia", "dan", "yang", "untuk", "tentang", "slang", "grammar", "what", "is", "the", "meaning", "of", "how", "to", "use")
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
                val searchRes = db.searchDictionary(tok, 2)
                foundEntries.addAll(searchRes)
            }
        }

        val uniqueEntries = foundEntries.distinctBy { it.id }.take(5)
        if (uniqueEntries.isNotEmpty()) {
            sb.append("📖 Bedah Kosakata dari Kamus (3.000+ Kata):\n")
            for (v in uniqueEntries) {
                sb.append("• ${v.english} [${v.pos} • ${v.level}] = ${v.indonesian}\n")
                sb.append("  Contoh: \"${v.exampleEn}\" (${v.exampleId})\n")
            }
            sb.append("\n")
        }

        if (sb.isEmpty()) {
            sb.append("💡 Tips Belajar Cepat:\n")
            sb.append("Ketik kata bahasa Inggris/Indonesia apa saja (misal: 'resilient', 'break down', 'Simple Past', atau tulis kalimatmu untuk dicek grammar-nya).\n\n")
            sb.append("🔑 Ingin diskusi bebas tingkat lanjut? Tempelkan Google Gemini API Key kamu di tombol 'Gemini API' di atas — tetap ringan tanpa AI lokal di HP!")
        }

        return sb.toString().trim()
    }

    fun translateSentenceOffline(input: String, db: EnglishLexiconDb): Pair<String, List<VocabEntry>> {
        val clean = input.trim()
        if (clean.isEmpty()) return "" to emptyList()

        val matches = db.searchDictionary(clean, 25)
        val exactMatch = matches.firstOrNull {
            it.english.equals(clean, ignoreCase = true) || it.indonesian.equals(clean, ignoreCase = true)
        }
        if (exactMatch != null) {
            val translated = if (exactMatch.english.equals(clean, ignoreCase = true)) {
                "${exactMatch.indonesian} (${exactMatch.pos} • ${exactMatch.level})"
            } else {
                "${exactMatch.english} (${exactMatch.pos} • ${exactMatch.level})"
            }
            return translated to matches
        }

        // Terjemahan kata-per-kata cerdas untuk kalimat pendek dari kamus 3.000++ kata
        val words = clean.split(Regex("\\s+"))
        if (words.size > 1) {
            val translatedWords = words.map { rawWord ->
                val stripped = rawWord.replace(Regex("[^a-zA-Z0-9'-]"), "")
                val punct = rawWord.substringAfter(stripped, "")
                val hit = db.searchDictionary(stripped, 1).firstOrNull {
                    it.english.equals(stripped, ignoreCase = true) || it.indonesian.equals(stripped, ignoreCase = true)
                }
                if (hit != null) {
                    val core = if (hit.english.equals(stripped, ignoreCase = true)) {
                        hit.indonesian.substringBefore("/").trim()
                    } else {
                        hit.english
                    }
                    core + punct
                } else {
                    rawWord
                }
            }
            return translatedWords.joinToString(" ") to matches
        }

        val topFallback = matches.firstOrNull()
        val fallbackText = if (topFallback != null) {
            "Hasil terdekat: ${topFallback.english} ↔ ${topFallback.indonesian}"
        } else {
            "Kata belum ditemukan di kamus lokal — coba kata dasar (misal: 'run', 'belajar', 'airport')."
        }
        return fallbackText to matches
    }
}
