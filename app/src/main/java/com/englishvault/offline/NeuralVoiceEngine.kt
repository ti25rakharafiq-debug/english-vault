package com.englishvault.offline

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * NeuralVoiceEngine — Mesin suara manusia 100% offline berbasis Sherpa-ONNX VITS VCTK (109 Speaker).
 * Menggunakan AudioTrack MODE_STREAM agar suara langsung keluar tanpa jeda macet atau limit buffer statis.
 */
object NeuralVoiceEngine {

    // Speaker ID terverifikasi pada model vits-vctk (0..108):
    // sid 10 = Cewek muda ceria | sid 21 = Pria dewasa berwibawa | sid 56 = Cowok muda santai | sid 39 = Wanita lembut
    enum class Persona(val speakerId: Int, val speed: Float, val addThinkingFiller: Boolean) {
        GAJAH(speakerId = 10, speed = 1.03f, addThinkingFiller = true),
        BUDI(speakerId = 21, speed = 0.92f, addThinkingFiller = false),
        RAKA(speakerId = 56, speed = 1.05f, addThinkingFiller = true),
        SARI(speakerId = 39, speed = 0.96f, addThinkingFiller = false),
        TRANSLATE(speakerId = 10, speed = 0.98f, addThinkingFiller = false)
    }

    private const val TAG = "NeuralVoice"
    @Volatile private var initFailed = false
    @Volatile private var tts: OfflineTts? = null
    @Volatile private var initializing = false
    private val initExecutor = Executors.newSingleThreadExecutor()
    private val speakExecutor = Executors.newSingleThreadExecutor()
    private val playGen = AtomicInteger(0)
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var activeTrack: AudioTrack? = null

    fun isReady(): Boolean = tts != null

    fun initAsync(context: Context) {
        if (tts != null || initializing || initFailed) return
        initializing = true
        val appCtx = context.applicationContext
        initExecutor.execute {
            try {
                System.loadLibrary("sherpa-onnx-jni")
                val bundled = appCtx.assets.list("tts_model")
                if (bundled.isNullOrEmpty()) {
                    initFailed = true
                    return@execute
                }

                val modelDir = File(appCtx.filesDir, "tts_model_vctk")
                val marker = File(modelDir, ".vctk_ok")
                val onnxFile = File(modelDir, "vits-vctk.onnx")
                val tokensFile = File(modelDir, "tokens.txt")
                val lexiconFile = File(modelDir, "lexicon.txt")

                if (!marker.exists() || !onnxFile.exists() || !tokensFile.exists()) {
                    modelDir.deleteRecursively()
                    copyAssetFolder(appCtx, "tts_model", modelDir)
                    if (!onnxFile.exists() || onnxFile.length() < 1_000_000L || !tokensFile.exists()) {
                        initFailed = true
                        return@execute
                    }
                    marker.writeText("ok")
                }

                val vits = OfflineTtsVitsModelConfig(
                    model = onnxFile.absolutePath,
                    lexicon = if (lexiconFile.exists()) lexiconFile.absolutePath else "",
                    tokens = tokensFile.absolutePath,
                    dataDir = "",
                    noiseScale = 0.667f,
                    noiseScaleW = 0.8f,
                    lengthScale = 1.0f
                )
                val modelCfg = OfflineTtsModelConfig(
                    vits = vits,
                    numThreads = 2,
                    debug = false,
                    provider = "cpu"
                )
                tts = OfflineTts(config = OfflineTtsConfig(model = modelCfg))
                Log.i(TAG, "VITS VCTK READY")
            } catch (t: Throwable) {
                Log.e(TAG, "Init gagal", t)
                tts = null
                initFailed = true
            } finally {
                initializing = false
            }
        }
    }

    fun personaFromPitchRate(pitch: Float, rate: Float): Persona = when {
        pitch <= 0.94f -> Persona.BUDI
        rate >= 1.02f -> Persona.RAKA
        pitch >= 1.06f -> Persona.GAJAH
        pitch in 0.95f..1.05f && rate < 0.95f -> Persona.SARI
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
        val engine = tts ?: return false
        val clean = rawText.replace(Regex("[\\p{So}\\p{Cn}]"), "").trim()
        if (clean.isEmpty()) {
            onStart?.let { mainHandler.post(it) }
            onDone?.let { mainHandler.post(it) }
            return true
        }

        val gen = playGen.incrementAndGet()
        stopAudioOnly()

        speakExecutor.execute {
            var track: AudioTrack? = null
            var started = false
            try {
                val sampleRate = engine.sampleRate()
                val chunks = buildNaturalPhrases(clean, conversational && persona.addThinkingFiller)
                val finalSpeed = if (slow) persona.speed * 0.80f else persona.speed

                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                track = AudioTrack(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                    minBuf * 2,
                    AudioTrack.MODE_STREAM,
                    AudioManager.AUDIO_SESSION_ID_GENERATE
                )
                activeTrack = track

                for ((idx, chunk) in chunks.withIndex()) {
                    if (playGen.get() != gen) break
                    val audio = engine.generate(
                        text = chunk.text,
                        sid = persona.speakerId,
                        speed = finalSpeed
                    )
                    if (playGen.get() != gen) break
                    val samples = audio.samples
                    if (samples.isNotEmpty()) {
                        if (!started) {
                            started = true
                            track.play()
                            onStart?.let { mainHandler.post(it) }
                        }
                        val pcm = ShortArray(samples.size) { i ->
                            (samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        }
                        track.write(pcm, 0, pcm.size)
                    }
                    if (idx < chunks.lastIndex && chunk.pauseMs > 0 && playGen.get() == gen) {
                        val silenceLen = (sampleRate * chunk.pauseMs) / 1000
                        if (silenceLen > 0) {
                            val silence = ShortArray(silenceLen)
                            track.write(silence, 0, silence.size)
                        }
                    }
                }

                if (started && playGen.get() == gen) {
                    // Tunggu buffer terakhir selesai diputar sebelum menutup track
                    Thread.sleep(220L)
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Speak gagal", t)
            } finally {
                try {
                    track?.pause()
                    track?.flush()
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
                if (activeTrack === track) activeTrack = null
                if (playGen.get() == gen) {
                    if (!started) onStart?.let { mainHandler.post(it) }
                    onDone?.let { mainHandler.post(it) }
                }
            }
        }
        return true
    }

    fun stop() {
        playGen.incrementAndGet()
        stopAudioOnly()
    }

    private fun stopAudioOnly() {
        try {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.stop()
            activeTrack?.release()
        } catch (_: Throwable) {
        } finally {
            activeTrack = null
        }
    }

    private data class PhraseChunk(val text: String, val pauseMs: Int)

    private fun buildNaturalPhrases(text: String, addFiller: Boolean): List<PhraseChunk> {
        val result = ArrayList<PhraseChunk>()
        var processed = text.replace(Regex("\\s+"), " ").trim()
        if (addFiller && processed.length > 22 && !processed.startsWith("Hi", true) && !processed.startsWith("Hello", true)) {
            val fillers = listOf("Hmm... ", "Well, ", "Let's see... ")
            val pick = fillers[kotlin.math.abs(processed.hashCode()) % fillers.size]
            processed = pick + processed
        }
        val parts = processed.split(Regex("(?<=[.!?])\\s+|(?<=\\.\\.\\.)\\s*|(?<=[,;:])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (p in parts) {
            val pause = when {
                p.endsWith("...") -> 420
                p.endsWith("?") || p.endsWith("!") -> 320
                p.endsWith(".") -> 270
                p.endsWith(",") || p.endsWith(";") -> 170
                else -> 120
            }
            result.add(PhraseChunk(p, pause))
        }
        return result
    }

    private fun copyAssetFolder(context: Context, assetPath: String, destDir: File) {
        val list = context.assets.list(assetPath) ?: return
        if (list.isEmpty()) {
            destDir.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output -> input.copyTo(output) }
            }
        } else {
            destDir.mkdirs()
            for (child in list) {
                copyAssetFolder(context, "$assetPath/$child", File(destDir, child))
            }
        }
    }
}
