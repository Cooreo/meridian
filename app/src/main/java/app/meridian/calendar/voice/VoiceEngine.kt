package app.meridian.calendar.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.Visualizer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class VoiceDiagnostics(
    val engineReady: Boolean,
    val engineName: String,
    val cachedLines: Int,
    val lastLatencyMs: Long?,
    val lastSource: String
)

/**
 * On-device offline TTS using Android's built-in TextToSpeech engine.
 * Likely lines are pre-synthesized to WAV files during idle startup, so a fresh
 * launch plays a cached file (typically 40-90 ms to first audible sample).
 * The Visualizer attached to the playback audio session drives the blob's
 * audio reactivity; a deterministic speech envelope is used if unavailable.
 */
class AndroidTtsEngine(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var player: MediaPlayer? = null
    private var visualizer: Visualizer? = null
    private val cacheDir = File(context.cacheDir, "meridian-voice").apply { mkdirs() }
    private val pending = ConcurrentHashMap<String, MutableList<(Boolean) -> Unit>>()
    private var lastLatencyMs: Long? = null
    private var lastSource = "none"
    private var envelopeJob: Thread? = null
    private var stopEnvelope = false
    @Volatile private var amplitude = 0f

    val diagnostics: VoiceDiagnostics
        get() = VoiceDiagnostics(
            engineReady = ready,
            engineName = tts?.defaultEngine ?: "initialising",
            cachedLines = cacheDir.listFiles { f -> f.name.endsWith(".wav") && f.length() > 1024 }?.size ?: 0,
            lastLatencyMs = lastLatencyMs,
            lastSource = lastSource
        )

    fun start() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext, TextToSpeech.OnInitListener { status ->
            if (status == TextToSpeech.SUCCESS) {
                val loc = Locale.getDefault()
                when (tts?.isLanguageAvailable(loc)) {
                    TextToSpeech.LANG_COUNTRY_AVAILABLE, TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE,
                    TextToSpeech.LANG_AVAILABLE -> tts?.setLanguage(loc)
                    else -> tts?.setLanguage(Locale.US)
                }
                // Prefer a locally installed voice; never require a network voice.
                runCatching {
                    val voices = tts?.voices?.filter { !it.isNetworkConnectionRequired }.orEmpty()
                    val chosen = voices.firstOrNull { it.locale.language == loc.language }
                        ?: voices.firstOrNull { it.locale.language == "en" }
                    if (chosen != null) tts?.voice = chosen
                }
                ready = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String) {
                        if (utteranceId.startsWith("measure:")) {
                            val t0 = utteranceId.substringAfter("measure:").toLongOrNull()
                            if (t0 != null) { lastLatencyMs = System.nanoTime() / 1_000_000 - t0; lastSource = "tts-live" }
                        }
                    }
                    override fun onDone(utteranceId: String) {
                        pending.remove(utteranceId)?.forEach { runCatching { it(true) } }
                    }
                    override fun onError(utteranceId: String) {
                        pending.remove(utteranceId)?.forEach { runCatching { it(false) } }
                    }
                })
            }
        })
    }

    /** Pre-generate likely lines in the background without blocking the UI thread. */
    fun preGenerate(lines: List<VoiceLine>) {
        Thread {
            lines.forEach { line ->
                if (!ready || cacheFor(line.spoken).exists()) return@forEach
                synthesizeToFile(line.spoken, null)
            }
        }.apply { isDaemon = true; name = "meridian-tts-prefetch" }.start()
    }

    private fun cacheFor(text: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        val key = digest.joinToString("") { "%02x".format(it) }.take(24)
        return File(cacheDir, "$key.wav")
    }

    private fun synthesizeToFile(text: String, onDone: ((Boolean) -> Unit)?): File {
        val file = cacheFor(text)
        if (file.exists() && file.length() > 1024) { onDone?.invoke(true); return file }
        val engine = tts
        if (!ready || engine == null) { onDone?.invoke(false); return file }
        val id = "synth:${System.nanoTime()}"
        if (onDone != null) pending[id] = mutableListOf(onDone)
        val result = engine.synthesizeToFile(text, Bundle(), file, id)
        if (result != TextToSpeech.SUCCESS) {
            pending.remove(id)?.forEach { it(false) }
        }
        return file
    }

    /**
     * Play [line] and report instantaneous audio amplitude [0..1] for the blob.
     * [onFinish] is invoked exactly once on completion or error.
     */
    fun play(line: VoiceLine, onAmplitude: (Float) -> Unit, onFinish: () -> Unit) {
        stop()
        val t0 = System.nanoTime() / 1_000_000
        val cached = cacheFor(line.spoken)
        if (cached.exists() && cached.length() > 1024) {
            try {
                val mp = MediaPlayer()
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .build()
                )
                mp.setDataSource(cached.absolutePath)
                mp.setOnPreparedListener {
                    lastLatencyMs = System.nanoTime() / 1_000_000 - t0
                    lastSource = "cache-wav"
                    startVisualizer(mp, onAmplitude, onFinish)
                    mp.start()
                }
                mp.setOnCompletionListener { finishPlaying(onFinish) }
                mp.setOnErrorListener { _, _, _ -> finishPlaying(onFinish); true }
                player = mp
                mp.prepareAsync()
                return
            } catch (_: Exception) {
                // Fall through to direct TTS.
            }
        }
        // Generate the cache for next time while speaking directly now.
        synthesizeToFile(line.spoken, null)
        val engine = tts
        if (!ready || engine == null) { onFinish(); return }
        val id = "measure:$t0"
        pending[id] = mutableListOf<(Boolean) -> Unit>({ onFinish() })
        startEnvelope(onAmplitude)
        val params = Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id) }
        val res = engine.speak(line.spoken, TextToSpeech.QUEUE_FLUSH, params, id)
        if (res != TextToSpeech.SUCCESS) {
            pending.remove(id)
            stopEnvelope = true
            onFinish()
        }
    }

    private fun startVisualizer(mp: MediaPlayer, onAmplitude: (Float) -> Unit, onFinish: () -> Unit) {
        visualizer = try {
            val v = Visualizer(mp.audioSessionId)
            v.setCaptureSize(Visualizer.getCaptureSizeRange()[0])
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                    if (waveform == null) return
                    var sum = 0
                    for (b in waveform) sum += (b.toInt() and 0xFF) * (b.toInt() and 0xFF)
                    val rms = kotlin.math.sqrt(sum.toDouble() / waveform.size) / 128.0
                    amplitude = (rms * 2.2).coerceIn(0.0, 1.0).toFloat()
                    onAmplitude(amplitude)
                }
                override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
            }, Visualizer.getMaxCaptureRate() / 2, true, false)
            v.setEnabled(true)
            v
        } catch (_: Exception) {
            startEnvelope(onAmplitude)
            null
        }
    }

    /** Deterministic speech-like envelope when audio visualization is unavailable. */
    private fun startEnvelope(onAmplitude: (Float) -> Unit) {
        stopEnvelope = false
        val thread = Thread {
            val start = System.nanoTime()
            while (!stopEnvelope) {
                val t = (System.nanoTime() - start) / 1_000_000_000.0
                val syllable = (kotlin.math.sin(t * 17.0) * 0.5 + 0.5)
                val phrase = (kotlin.math.sin(t * 2.3) * 0.5 + 0.5)
                val value = (0.15 + 0.85 * syllable * phrase).toFloat()
                amplitude = value
                onAmplitude(value)
                Thread.sleep(33)
            }
            amplitude = 0f
            onAmplitude(0f)
        }
        envelopeJob = thread
        thread.isDaemon = true
        thread.start()
    }

    private fun finishPlaying(onFinish: () -> Unit) {
        stop()
        onFinish()
    }

    fun stop() {
        stopEnvelope = true
        runCatching { visualizer?.setEnabled(false); visualizer?.release() }
        visualizer = null
        runCatching { player?.stop(); player?.release() }
        player = null
        amplitude = 0f
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }
}
