package com.englishvault.offline

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Build
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * NeuralVoiceEngine — Mesin suara manusia 100% offline berbasis Sherpa-ONNX VITS Multi-Speaker.
 * Mendukung karakteristik suara unik (cowok/cewek), intonasi alami, jeda napas antar klausa,
 * serta efek berpikir untuk percakapan Maskot & Tutor.
 */
object NeuralVoiceEngine {

    enum class Persona(val speakerId: Int, val speed: Float, val addThinkingFiller: Boolean) {
        GAJAH(speakerId = 12, speed = 1.03f, addThinkingFiller = true),   // Cewek muda ceria & ramah
        BUDI(speakerId = 45, speed = 0.91f, addThinkingFiller = false),   // Pria dewasa berwibawa & jelas
        RAKA(speakerId = 78, speed = 1.06f, addThinkingFiller = true),    // Cowok muda santai & kasual
        SARI(speakerId = 24, speed = 0.96f, addThinkingFiller = false),   // Wanita lembut & artikulatif
        TRANSLATE(speakerId = 12, speed = 0.98f, addThinkingFiller = false)
    }

    private const val TAG = "NeuralVoice"
    @Volatile private var initFailed = false
    @Volatile private var tts: OfflineTts? = null
    @Volatile private var initializing = false
    private val executor = Executors.newSingleThreadExecutor()
    private val playGen = AtomicInteger(0)
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var activeTrack: AudioTrack? = null

    fun isReady(): Boolean = tts != null

    private fun reportError(ctx: Context, msg: String, t: Throwable?) {
        if (t != null) Log.e(TAG, msg, t) else Log.e(TAG, msg)
        mainHandler.post {
            try {
                Toast.makeText(ctx, ("NeuralVoice: " + msg).take(200), Toast.LENGTH_LONG).show()
            } catch (_: Throwable) {
            }
        }
    }

    fun initAsync(context: Context) {
        if (tts != null || initializing || initFailed) return
        initializing = true
        val appCtx = context.applicationContext
        Log.i(TAG, "initAsync: mulai, abi=${Build.SUPPORTED_ABIS.joinToString()}")
        executor.execute {
            val t0 = System.currentTimeMillis()
            try {
                try {
                    System.loadLibrary("sherpa-onnx-jni")
                    Log.i(TAG, "native lib sherpa-onnx-jni OK")
                } catch (e: UnsatisfiedLinkError) {
                    initFailed = true
                    reportError(appCtx, "load libsherpa-onnx-jni gagal: ${e.message}", e)
                    return@execute
                }

                val bundled = appCtx.assets.list("tts_model")
                Log.i(TAG, "assets/tts_model: ${bundled?.joinToString() ?: "null"}")
                if (bundled == null || bundled.isEmpty()) {
                    initFailed = true
                    reportError(appCtx, "assets/tts_model kosong, model tidak ter-bundle di APK", null)
                    return@execute
                }

                val modelDir = File(appCtx.filesDir, "tts_model")
                val marker = File(modelDir, ".copy_ok")
                val onnxFile = File(modelDir, "en_US-libritts_r-medium.onnx")
                val tokensFile = File(modelDir, "tokens.txt")
                val dataDir = File(modelDir, "espeak-ng-data")

                if (!marker.exists() || !onnxFile.exists() || !tokensFile.exists() || !dataDir.isDirectory) {
                    Log.i(TAG, "salin model -> ${modelDir.absolutePath} (marker=${marker.exists()})")
                    modelDir.deleteRecursively()
                    copyAssetFolder(appCtx, "tts_model", modelDir)
                    Log.i(
                        TAG,
                        "salin selesai ${System.currentTimeMillis() - t0}ms onnx=${onnxFile.length()}B " +
                            "tokens=${tokensFile.exists()} espeak=${dataDir.isDirectory}"
                    )
                    if (onnxFile.length() < 1_000_000L || !tokensFile.exists() || !dataDir.isDirectory) {
                        initFailed = true
                        reportError(appCtx, "hasil salin tidak lengkap (onnx/tokens/espeak-ng-data)", null)
                        return@execute
                    }
                    marker.writeText("ok")
                } else {
                    Log.i(TAG, "model sudah lengkap di ${modelDir.absolutePath}, onnx=${onnxFile.length()}B")
                }

                val vits = OfflineTtsVitsModelConfig(
                    model = onnxFile.absolutePath,
                    tokens = tokensFile.absolutePath,
                    dataDir = dataDir.absolutePath,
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
                Log.i(TAG, "membuat OfflineTts ...")
                val created = OfflineTts(config = OfflineTtsConfig(model = modelCfg))
                tts = created
                Log.i(TAG, "READY sampleRate=${created.sampleRate()} total=${System.currentTimeMillis() - t0}ms")
            } catch (t: Throwable) {
                tts = null
                initFailed = true
                reportError(appCtx, "init GAGAL: ${t.javaClass.simpleName}: ${t.message}", t)
            } finally {
                initializing = false
            }
        }
    }

    /** Memilih karakter suara cowok/cewek secara otomatis berdasarkan parameter pitch & rate lama */
    fun personaFromPitchRate(pitch: Float, rate: Float): Persona = when {
        pitch <= 0.94f -> Persona.BUDI     // Pria dewasa berwibawa (Pak Budi)
        rate >= 1.02f -> Persona.RAKA      // Cowok muda santai (Bang Raka)
        pitch >= 1.06f -> Persona.GAJAH    // Maskot Gajah ceria
        pitch in 0.95f..1.05f && rate < 0.95f -> Persona.SARI // Wanita lembut (Bu Sari)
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
        if (engine == null) {
            Log.i(TAG, "speak: engine belum siap (initializing=$initializing, failed=$initFailed) -> fallback TTS bawaan")
            return false
        }
        val appCtx = context.applicationContext
        val clean = rawText.replace(Regex("[\\p{So}\\p{Cn}]"), "").trim()
        if (clean.isEmpty()) {
            onStart?.let { mainHandler.post(it) }
            onDone?.let { mainHandler.post(it) }
            return true
        }

        val gen = playGen.incrementAndGet()
        stopAudioOnly()
        Log.i(TAG, "speak: persona=${persona.name} sid=${persona.speakerId} len=${clean.length} slow=$slow conv=$conversational gen=$gen")

        executor.execute {
            try {
                val sampleRate = engine.sampleRate()
                val chunks = buildNaturalPhrases(clean, conversational && persona.addThinkingFiller)
                val fullSamples = ArrayList<Float>()
                val finalSpeed = if (slow) persona.speed * 0.80f else persona.speed

                for ((idx, chunk) in chunks.withIndex()) {
                    if (playGen.get() != gen) {
                        Log.i(TAG, "speak: dibatalkan (gen berubah) di chunk $idx")
                        return@execute
                    }
                    val audio = engine.generate(
                        text = chunk.text,
                        sid = persona.speakerId,
                        speed = finalSpeed
                    )
                    Log.i(TAG, "speak: chunk $idx -> ${audio.samples.size} sampel")
                    for (s in audio.samples) fullSamples.add(s)
                    if (idx < chunks.lastIndex && chunk.pauseMs > 0) {
                        val silenceCount = (sampleRate * chunk.pauseMs) / 1000
                        repeat(silenceCount) { fullSamples.add(0f) }
                    }
                }

                if (playGen.get() != gen || fullSamples.isEmpty()) {
                    Log.w(TAG, "speak: tidak diputar (gen berubah atau sampel kosong, n=${fullSamples.size})")
                    return@execute
                }
                playPcmFloat(fullSamples, sampleRate, gen, onStart)
            } catch (t: Throwable) {
                reportError(appCtx, "speak GAGAL: ${t.javaClass.simpleName}: ${t.message}", t)
            } finally {
                if (playGen.get() == gen) {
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
                p.endsWith("...") -> 460
                p.endsWith("?") || p.endsWith("!") -> 360
                p.endsWith(".") -> 310
                p.endsWith(",") || p.endsWith(";") -> 190
                else -> 140
            }
            result.add(PhraseChunk(p, pause))
        }
        return result
    }

    private fun playPcmFloat(samples: List<Float>, sampleRate: Int, gen: Int, onStart: (() -> Unit)?) {
        val pcm16 = ShortArray(samples.size) { i ->
            (samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
        }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, pcm16.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        activeTrack = track
        track.write(pcm16, 0, pcm16.size)
        if (playGen.get() != gen) {
            stopAudioOnly()
            return
        }
        onStart?.let { mainHandler.post(it) }
        Log.i(TAG, "play: samples=${pcm16.size} sr=$sampleRate trackState=${track.state} dur=${(pcm16.size * 1000L) / sampleRate}ms")
        track.play()
        Log.i(TAG, "play: playState=${track.playState}")
        val durationMs = (pcm16.size * 1000L) / sampleRate
        Thread.sleep(durationMs + 120L)
        if (playGen.get() == gen) stopAudioOnly()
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
