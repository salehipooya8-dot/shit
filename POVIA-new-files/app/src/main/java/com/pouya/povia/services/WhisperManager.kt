package com.pouya.povia.services

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.pouya.povia.commands.AppLauncher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.sqrt

/** Whisper model files (downloaded once into the app's private storage). */
class WhisperModels(ctx: Context) {
    private data class Spec(val key: String, val file: String, val minBytes: Long)

    private val specs = listOf(
        Spec("wsmall", "ggml-small-q5_1.bin", 150_000_000L),
        Spec("wbase", "ggml-base-q5_1.bin", 50_000_000L)
    )
    private val dir = File(ctx.filesDir, "whisper").apply { mkdirs() }

    private fun valid(s: Spec) = File(dir, s.file).let { it.exists() && it.length() >= s.minBytes }

    private val _status = MutableStateFlow(specs.associate { it.key to ModelStatus(installed = valid(it)) })
    val status: StateFlow<Map<String, ModelStatus>> = _status.asStateFlow()

    private fun set(key: String, st: ModelStatus) {
        _status.value = _status.value + (key to st)
    }

    /** The most accurate installed model (small first, then base). */
    fun modelFile(): File? = specs.firstOrNull { valid(it) }?.let { File(dir, it.file) }

    fun download(key: String) {
        val spec = specs.firstOrNull { it.key == key } ?: return
        if ((_status.value[key]?.progress ?: -1) >= 0) return
        set(key, ModelStatus(progress = 0))
        Thread {
            val part = File(dir, spec.file + ".part")
            try {
                val conn = URL("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/${spec.file}")
                    .openConnection() as HttpURLConnection
                conn.connectTimeout = 20000
                conn.readTimeout = 30000
                conn.connect()
                if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(65536)
                        var read = 0L
                        var lastPct = -1
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            if (total > 0) {
                                val pct = (read * 99 / total).toInt()
                                if (pct != lastPct) { lastPct = pct; set(key, ModelStatus(progress = pct)) }
                            }
                        }
                    }
                }
                if (part.length() < spec.minBytes) throw IOException("فایل دانلودشده ناقص است؛ دوباره دانلود کن.")
                val dest = File(dir, spec.file)
                dest.delete()
                part.renameTo(dest)
                set(key, ModelStatus(installed = true))
            } catch (e: Exception) {
                part.delete()
                set(key, ModelStatus(error = e.message ?: "دانلود ناموفق بود."))
            }
        }.start()
    }
}

/**
 * Offline speech-to-text with Whisper: records with AudioRecord, ends the recording by itself after about
 * 1.2 s of silence (energy-based VAD), then transcribes on a worker thread. Persian and English are
 * detected automatically. Delivers the text through the same listener as the other engines.
 */
class WhisperManager(private val ctx: Context, private val listener: SpeechManager.Listener) {

    val models = WhisperModels(ctx)
    private val engine = WhisperEngine()
    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var loadedPath: String? = null
    private var session: Session? = null

    fun isReady(): Boolean = WhisperEngine.available && models.modelFile() != null

    fun start() {
        release()
        val file = models.modelFile()
        if (!WhisperEngine.available) {
            listener.onFailure("این نسخه‌ی برنامه بدون موتور Whisper ساخته شده. موتور را روی «خودکار» یا «Vosk» بگذار.")
            return
        }
        if (file == null) {
            listener.onFailure("مدل Whisper دانلود نشده. از تنظیمات دانلودش کن.")
            return
        }
        val s = Session(file.absolutePath, buildPrompt())
        session = s
        s.start()
    }

    /** Ends the recording now and still transcribes what was said. */
    fun stop() {
        session?.finishNow = true
    }

    /** Cancels without delivering anything. */
    fun release() {
        session?.cancelled = true
        session = null
    }

    /** Hint text that biases Whisper toward commands and the user's own app names. */
    private fun buildPrompt(): String {
        val apps = try {
            AppLauncher(ctx).installedApps().map { it.label }.distinct().take(30)
        } catch (e: Exception) {
            emptyList()
        }
        return "تلگرام، واتساپ، اینستاگرام، بلوتوث، وای‌فای، چراغ قوه، Open WhatsApp. " + apps.joinToString("، ")
    }

    private inner class Session(private val modelPath: String, private val prompt: String) : Thread("povia-whisper") {
        @Volatile var cancelled = false
        @Volatile var finishNow = false

        private fun fail(msg: String) {
            main.post {
                if (session === this) {
                    session = null
                    listener.onFailure(msg)
                }
            }
        }

        private fun open(source: Int, bufSize: Int): AudioRecord? = try {
            AudioRecord(source, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize)
        } catch (e: Exception) {
            null
        }

        override fun run() {
            var rec: AudioRecord? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val bufSize = maxOf(minBuf * 2, 8192)
                rec = open(MediaRecorder.AudioSource.VOICE_RECOGNITION, bufSize)
                if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec?.release()
                    rec = open(MediaRecorder.AudioSource.MIC, bufSize)
                }
                if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                    fail("میکروفون باز نشد. مجوز یا برنامه‌ی دیگری که میکروفون را گرفته بررسی شود.")
                    return
                }
                rec.startRecording()
                if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    fail("میکروفون شروع نشد.")
                    return
                }

                val frame = ShortArray(FRAME)
                val pcm = ShortArray(SAMPLE_RATE * (MAX_SPEECH_SEC + 2))
                var len = 0
                var speaking = false
                var loudRun = 0
                var speechStart = 0
                var lastVoice = 0L
                var floor = 0.0
                var calib = 0
                val start = SystemClock.elapsedRealtime()

                while (!cancelled) {
                    val n = rec.read(frame, 0, frame.size)
                    if (n < 0) { fail("خواندن از میکروفون ناموفق بود."); return }
                    if (n == 0) continue
                    if (len + n > pcm.size) break
                    System.arraycopy(frame, 0, pcm, len, n)
                    len += n

                    var sum = 0.0
                    for (i in 0 until n) sum += frame[i].toDouble() * frame[i].toDouble()
                    val rms = sqrt(sum / n)
                    val now = SystemClock.elapsedRealtime()

                    if (calib < CALIBRATION_FRAMES) {          // first 300 ms: measure room noise
                        floor += rms
                        calib++
                        if (calib == CALIBRATION_FRAMES) floor = maxOf(floor / CALIBRATION_FRAMES, 60.0)
                        continue
                    }
                    val threshold = maxOf(floor * 3.0, 450.0)
                    if (!speaking) {
                        if (rms > threshold) loudRun++ else { loudRun = 0; floor = floor * 0.97 + rms * 0.03 }
                        if (loudRun >= 5) {                    // 100 ms of voice = speech started
                            speaking = true
                            speechStart = maxOf(0, len - loudRun * FRAME - PRE_ROLL)
                            lastVoice = now
                        }
                    } else {
                        if (rms > threshold * 0.6) lastVoice = now   // lower bar inside a sentence: short pauses do not cut it
                        if (now - lastVoice >= END_SILENCE_MS) break
                        if (len - speechStart >= SAMPLE_RATE * MAX_SPEECH_SEC) break
                    }
                    if (finishNow) break
                    if (!speaking && now - start > NO_SPEECH_TIMEOUT_MS) {
                        fail("صدایی نشنیدم. دوباره تلاش کن.")
                        return
                    }
                }
                if (cancelled) return
                if (!speaking) { fail("صدایی تشخیص داده نشد. دوباره تلاش کن."); return }

                // free the microphone before the (slow) decoding starts
                val silenceMs = SystemClock.elapsedRealtime() - lastVoice
                try { rec.stop() } catch (e: Exception) { /* ignore */ }
                rec.release()
                rec = null

                val trim = maxOf(0L, silenceMs * 16 - 4800).toInt()           // keep 300 ms of tail
                val end = maxOf(speechStart + 1600, len - trim).coerceAtMost(len)
                val count = maxOf(end - speechStart, MIN_SAMPLES)             // whisper needs >= 1 s of audio
                val floats = FloatArray(count)
                var peak = 0f
                for (i in 0 until end - speechStart) {
                    val v = pcm[speechStart + i] / 32768f
                    floats[i] = v
                    peak = maxOf(peak, abs(v))
                }
                if (peak in 0.001f..0.25f) {                                   // quiet microphone: raise the level
                    val gain = minOf(0.6f / peak, 8f)
                    for (i in floats.indices) floats[i] *= gain
                }

                main.post { if (session === this && !cancelled) listener.onPartial("در حال تشخیص…") }

                val secs = floats.size / SAMPLE_RATE.toFloat()
                val audioCtx = (secs * 50f + 100f).toInt().coerceIn(384, 1500)   // shorter audio window = faster
                val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

                val raw: String? = synchronized(lock) {
                    if (loadedPath != modelPath) {
                        loadedPath = null
                        if (!engine.load(modelPath)) return@synchronized null
                        loadedPath = modelPath
                    }
                    engine.transcribe(floats, "auto", prompt, threads, audioCtx)
                }
                if (cancelled) return
                if (raw == null) {
                    fail("بارگذاری مدل Whisper ناموفق بود؛ حافظه کافی نیست یا فایل مدل خراب است. مدل را دوباره دانلود کن.")
                    return
                }
                val text = Regex("\\[[^\\]]*\\]|\\([^)]*\\)|♪").replace(raw, " ").replace(Regex("\\s+"), " ").trim()
                if (text.length < 2) { fail("چیزی تشخیص داده نشد. دوباره تلاش کن."); return }
                main.post {
                    if (session === this && !cancelled) {
                        session = null
                        listener.onFinal(listOf(text))
                    }
                }
            } catch (e: OutOfMemoryError) {
                fail("حافظه‌ی گوشی برای Whisper کافی نیست. مدل «سریع» را استفاده کن.")
            } catch (e: Throwable) {
                if (!cancelled) fail("خطا در Whisper: ${e.message}")
            } finally {
                try { rec?.stop() } catch (e: Exception) { /* ignore */ }
                try { rec?.release() } catch (e: Exception) { /* ignore */ }
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME = 320                       // 20 ms
        const val CALIBRATION_FRAMES = 15
        const val PRE_ROLL = 6400                   // 400 ms kept before the first voice
        const val MIN_SAMPLES = 20000               // 1.25 s
        const val MAX_SPEECH_SEC = 15
        /** Pause that ends a sentence. Allowed range 1000..1500 ms: lower = faster, higher = tolerates long pauses. */
        const val END_SILENCE_MS = 1200L
        const val NO_SPEECH_TIMEOUT_MS = 7000L
    }
}
