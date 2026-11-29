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
import kotlin.math.abs

/**
 * NeuralVoiceEngine — Mesin suara manusia 100% offline berbasis Sherpa-ONNX Piper VCTK (109 Speaker).
 * - Single-pass generation agar respons suara instan (< 1 detik) tanpa jeda panjang.
 * - Pemetaan speakerId unik untuk Maskot Gajah, Pak Budi, Bang Raka, Bu Sari, dan Luna.
 */
object NeuralVoiceEngine {

    // Pemetaan speakerId terverifikasi pada vits-piper-en_GB-vctk-medium (109 pembicara UK):
    // sid 10 = Cewek ceria (Maskot Gajah)
    // sid 21 = Pria dewasa berwibawa (Pak Budi - Guru Klasik)
    // sid 56 = Cowok muda santai (Bang Raka - Bro Santai)
    // sid 39 = Wanita hangat & lembut (Bu Sari - Mentor Ramah)
    // sid 72 = Cewek muda ekspresif (Luna - Gen-Z Slang)
    enum class Persona(val speakerId: Int, val speed: Float, val addThinkingFiller: Boolean) {
        GAJAH(speakerId = 10, speed = 1.03f, addThinkingFiller = true),
        BUDI(speakerId = 21, speed = 0.92f, addThinkingFiller = false),
        RAKA(speakerId = 56, speed = 1.04f, addThinkingFiller = true),
        SARI(speakerId = 39, speed = 0.95f, addThinkingFiller = false),
        LUNA(speakerId = 72, speed = 1.06f, addThinkingFiller = true),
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

                val modelDir = File(appCtx.filesDir, "tts_model_piper_vctk")
                val marker = File(modelDir, ".piper_vctk_ok")

                if (!marker.exists()) {
                    modelDir.deleteRecursively()
                    copyAssetFolder(appCtx, "tts_model", modelDir)
                    marker.writeText("ok")
                }

                val onnxFile = modelDir.listFiles()?.firstOrNull { it.name.endsWith(".onnx") }
                val tokensFile = File(modelDir, "tokens.txt")
                val dataDir = File(modelDir, "espeak-ng-data")
                val lexiconFile = File(modelDir, "lexicon.txt")

                if (onnxFile == null || !onnxFile.exists() || onnxFile.length() < 1_000_000L || !tokensFile.exists()) {
                    initFailed = true
                    return@execute
                }

                val vits = OfflineTtsVitsModelConfig(
                    model = onnxFile.absolutePath,
                    lexicon = if (lexiconFile.exists()) lexiconFile.absolutePath else "",
                    tokens = tokensFile.absolutePath,
                    dataDir = if (dataDir.isDirectory) dataDir.absolutePath else "",
                    noiseScale = 0.667f,
                    noiseScaleW = 0.8f,
                    lengthScale = 1.0f
                )
                val modelCfg = OfflineTtsModelConfig(
                    vits = vits,
                    numThreads = 4,
                    debug = false,
                    provider = "cpu"
                )
                tts = OfflineTts(config = OfflineTtsConfig(model = modelCfg))
                Log.i(TAG, "Piper VCTK READY: ${onnxFile.name}")
            } catch (t: Throwable) {
                Log.e(TAG, "Init gagal", t)
                tts = null
                initFailed = true
            } finally {
                initializing = false
            }
        }
    }

    /**
     * Cocok 100% dengan nilai persis di MascotCharacterView.PERSONAS:
     * - Pak Budi : pitch = 0.85f, rate = 0.90f
     * - Bang Raka: pitch = 0.95f, rate = 1.02f
     * - Bu Sari  : pitch = 1.15f, rate = 0.94f
     * - Luna     : pitch = 1.28f, rate = 1.05f
     */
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
        val engine = tts ?: return false
        val clean = rawText.replace(Regex("[\\p{So}\\p{Cn}]"), "").replace(Regex("\\s+"), " ").trim()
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
                val spokenText = formatConversationalText(clean, conversational && persona.addThinkingFiller)
                val finalSpeed = if (slow) persona.speed * 0.80f else persona.speed

                // Single-pass generation: tanda baca (, . ? ! ...) otomatis menghasilkan jeda & intonasi alami di Piper VITS
                val audio = engine.generate(
                    text = spokenText,
                    sid = persona.speakerId,
                    speed = finalSpeed
                )
                if (playGen.get() != gen) return@execute

                val samples = audio.samples
                if (samples.isNotEmpty()) {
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

                    val pcm = ShortArray(samples.size) { i ->
                        (samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    }
                    started = true
                    track.play()
                    onStart?.let { mainHandler.post(it) }

                    var offset = 0
                    val chunkSamples = 4096
                    while (offset < pcm.size && playGen.get() == gen) {
                        val count = minOf(chunkSamples, pcm.size - offset)
                        val written = track.write(pcm, offset, count)
                        if (written <= 0) break
                        offset += written
                    }
                    if (playGen.get() == gen) {
                        Thread.sleep(160L)
                    }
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

    private fun formatConversationalText(text: String, addFiller: Boolean): String {
        if (!addFiller || text.length <= 24) return text
        if (text.startsWith("Hi", true) || text.startsWith("Hello", true)) return text
        val fillers = listOf("Hmm... ", "Well, ", "Let's see... ")
        return fillers[abs(text.hashCode()) % fillers.size] + text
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
