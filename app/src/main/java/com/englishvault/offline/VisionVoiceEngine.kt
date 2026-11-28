package com.englishvault.offline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object VisionVoiceEngine {

    fun loadScaledBitmapFromUri(ctx: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
        return try {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, optsBounds)
            }
            var sample = 1
            while (optsBounds.outWidth / sample > maxDim || optsBounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val optsDecode = BitmapFactory.Options().apply { inSampleSize = sample }
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, optsDecode)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun runOfflineOcr(bitmap: Bitmap, onResult: (String) -> Unit, onError: (String) -> Unit) {
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val extracted = visionText.text.trim()
                    if (extracted.isEmpty()) {
                        onError("Tidak ada teks yang terbaca pada foto. Coba foto lebih dekat & jelas.")
                    } else {
                        onResult(extracted)
                    }
                }
                .addOnFailureListener { e ->
                    onError("Gagal memindai OCR: ${e.message ?: "Error tidak diketahui"}")
                }
        } catch (e: Exception) {
            onError("Error OCR: ${e.message}")
        }
    }

    fun analyzeImageWithGemini(
        bitmap: Bitmap,
        ocrFallbackText: String,
        userInstruction: String,
        apiKey: String
    ): Pair<String, String>? {
        val cleanKey = apiKey.trim().replace("\"", "").replace("'", "")
        if (cleanKey.isEmpty()) return null

        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        val base64Img = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val models = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite")
        for (model in models) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 25000
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", cleanKey)
                    if (cleanKey.startsWith("AQ.")) {
                        setRequestProperty("Authorization", "Bearer $cleanKey")
                    }
                    doOutput = true
                }

                val promptText = """
Kamu adalah Tutor Bahasa Inggris & Penerjemah Visual.
Instruksi pengguna: $userInstruction
Teks OCR terbaca: "$ocrFallbackText"
Tugasmu:
1. Transkripsikan teks bahasa Inggris yang terlihat di gambar secara akurat.
2. Terjemahkan ke dalam bahasa Indonesia yang natural.
3. Jelaskan kosakata penting atau jawaban/grammar jika gambar berisi soal atau bacaan.
""".trimIndent()

                val partsArr = JSONArray().apply {
                    put(JSONObject().put("text", promptText))
                    put(JSONObject().put("inline_data", JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", base64Img)
                    }))
                }

                val payload = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().put("parts", partsArr))
                    })
                }

                OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(payload.toString()) }
                if (conn.responseCode in 200..299) {
                    val raw = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8")).use { it.readText() }
                    val text = JSONObject(raw).optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                    if (!text.isNullOrEmpty()) {
                        return "Google Gemini Vision ($model)" to text
                    }
                }
            } catch (_: Exception) {}
        }
        return null
    }
}
