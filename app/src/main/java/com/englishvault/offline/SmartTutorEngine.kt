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
                        hit.indonesian.substringBefore("/").substringBefore(";").trim()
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
            "Kata belum ditemukan di kamus lokal."
        }
        return fallbackText to matches
    }
}
