package com.englishvault.offline

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * NeuralVoiceEngine — Mesin suara multi-karakter respons instan (< 50ms) & ukuran APK ramping.
 * Memanfaatkan multi-voice lokal perangkat (pria/wanita US & UK), prosody chunking (jeda tanda baca),
 * filler percakapan alami, serta kalibrasi pitch & rate spesifik untuk setiap karakter.
 */
object NeuralVoiceEngine {

    enum class Persona(
        val pitch: Float,
        val rate: Float,
        val preferMale: Boolean,
        val preferUk: Boolean,
        val addThinkingFiller: Boolean
    ) {
        GAJAH(pitch = 1.12f, rate = 1.02f, preferMale = false, preferUk = false, addThinkingFiller = true),
        BUDI(pitch = 0.82f, rate = 0.90f, preferMale = true, preferUk = true, addThinkingFiller = false),
        RAKA(pitch = 0.94f, rate = 1.05f, preferMale = true, preferUk = false, addThinkingFiller = true),
        SARI(pitch = 1.10f, rate = 0.93f, preferMale = false, preferUk = true, addThinkingFiller = false),
        LUNA(pitch = 1.24f, rate = 1.06f, preferMale = false, preferUk = false, addThinkingFiller = true),
        TRANSLATE(pitch = 1.04f, rate = 0.96f, preferMale = false, preferUk = false, addThinkingFiller = false)
    }

    private const val TAG = "NeuralVoice"
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initializing = false
    private var cachedVoices: List<Voice> = emptyList()
    private val playGen = AtomicInteger(0)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun isReady(): Boolean = ready && tts != null

    fun initAsync(context: Context) {
        if (ready || initializing) return
        initializing = true
        val appCtx = context.applicationContext
        mainHandler.post {
            try {
                var engineRef: TextToSpeech? = null
                engineRef = TextToSpeech(appCtx) { status ->
                    initializing = false
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = engineRef ?: return@TextToSpeech
                        val res = engine.setLanguage(Locale.US)
                        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engine.setLanguage(Locale.ENGLISH)
                        }
                        try {
                            cachedVoices = engine.voices
                                ?.filter { it.locale.language.equals("en", ignoreCase = true) && !it.isNetworkConnectionRequired }
                                ?: emptyList()
                        } catch (_: Throwable) {
                            cachedVoices = emptyList()
                        }
                        tts = engine
                        ready = true
                        Log.i(TAG, "TTS siap dengan ${cachedVoices.size} suara lokal")
                    } else {
                        ready = false
                        Log.e(TAG, "TTS gagal init status=$status")
                    }
                }
            } catch (t: Throwable) {
                initializing = false
                ready = false
                Log.e(TAG, "Exception init TTS", t)
            }
        }
    }

    fun personaFromPitchRate(pitch: Float, rate: Float): Persona = when {
        pitch <= 0.90f -> Persona.BUDI
        pitch in 0.91f..1.00f && rate >= 1.00f -> Persona.RAKA
        pitch >= 1.22f -> Persona.LUNA
        pitch in 1.10f..1.21f -> Persona.SARI
        else -> Persona.GAJAH
    }

    fun speak(
        context: Context,
        rawText: String,
        persona: Persona = Persona.GAJAH,
        slow: Boolean = false,
        conversational: Boolean = false,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null
    ): Boolean {
        initAsync(context)
        val engine = tts
        if (!ready || engine == null) return false

        val clean = rawText.replace(Regex("[\\p{So}\\p{Cn}]"), "").replace(Regex("\\s+"), " ").trim()
        if (clean.isEmpty()) {
            onStart?.let { mainHandler.post(it) }
            onDone?.let { mainHandler.post(it) }
            return true
        }

        val gen = playGen.incrementAndGet()
        try {
            engine.stop()
        } catch (_: Throwable) {
        }

        val chunks = buildNaturalPhrases(clean, conversational && persona.addThinkingFiller)
        if (chunks.isEmpty()) {
            onStart?.let { mainHandler.post(it) }
            onDone?.let { mainHandler.post(it) }
            return true
        }

        applyPersonaVoice(engine, persona, slow)

        val finalUid = "NV_${gen}_${chunks.lastIndex}"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == "NV_${gen}_0") {
                    onStart?.let { mainHandler.post(it) }
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == finalUid) {
                    onDone?.let { mainHandler.post(it) }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == finalUid) {
                    onDone?.let { mainHandler.post(it) }
                }
            }
        })

        for ((idx, chunk) in chunks.withIndex()) {
            val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val uid = "NV_${gen}_$idx"
            val params = Bundle()
            engine.speak(chunk.text, queueMode, params, uid)
            if (idx < chunks.lastIndex && chunk.pauseMs > 0) {
                engine.playSilentUtterance(chunk.pauseMs.toLong(), TextToSpeech.QUEUE_ADD, "NV_SIL_${gen}_$idx")
            }
        }
        return true
    }

    fun stop() {
        playGen.incrementAndGet()
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
    }

    private fun applyPersonaVoice(engine: TextToSpeech, persona: Persona, slow: Boolean) {
        try {
            if (cachedVoices.isNotEmpty()) {
                val targetCountry = if (persona.preferUk) "GB" else "US"
                val genderTag = if (persona.preferMale) "male" else "female"
                val best = cachedVoices.maxByOrNull { v ->
                    var score = 0
                    val name = v.name.lowercase(Locale.ROOT)
                    if (v.locale.country.equals(targetCountry, ignoreCase = true)) score += 4
                    if (persona.preferMale && (name.contains("male") || name.contains("iol") || name.contains("rjs") || name.contains("gba") || name.contains("tpf"))) score += 5
                    if (!persona.preferMale && (name.contains("female") || name.contains("sfg") || name.contains("tpd") || name.contains("fis") || name.contains("gbb"))) score += 5
                    if (v.quality >= Voice.QUALITY_HIGH) score += 2
                    if (name.contains(genderTag)) score += 3
                    score
                }
                if (best != null) {
                    engine.voice = best
                } else {
                    engine.language = if (persona.preferUk) Locale.UK else Locale.US
                }
            } else {
                engine.language = if (persona.preferUk) Locale.UK else Locale.US
            }
        } catch (_: Throwable) {
        }
        engine.setPitch(persona.pitch)
        engine.setSpeechRate(if (slow) persona.rate * 0.78f else persona.rate)
    }

    private data class PhraseChunk(val text: String, val pauseMs: Int)

    private fun buildNaturalPhrases(text: String, addFiller: Boolean): List<PhraseChunk> {
        var processed = text
        if (addFiller && processed.length > 22 && !processed.startsWith("Hi", true) && !processed.startsWith("Hello", true)) {
            val fillers = listOf("Hmm... ", "Well, ", "Let's see... ")
            processed = fillers[abs(processed.hashCode()) % fillers.size] + processed
        }
        val parts = processed.split(Regex("(?<=[.!?])\\s+|(?<=\\.\\.\\.)\\s*|(?<=[,;:])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return parts.map { p ->
            val pause = when {
                p.endsWith("...") -> 380
                p.endsWith("?") || p.endsWith("!") -> 280
                p.endsWith(".") -> 240
                p.endsWith(",") || p.endsWith(";") -> 140
                else -> 90
            }
            PhraseChunk(p, pause)
        }
    }
}
