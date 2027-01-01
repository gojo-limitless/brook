package com.local.brook

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Self-contained, 100% offline English voice engine powered by Sherpa-ONNX +
 * Moonshine v2 Tiny English (bundled directly inside APK assets — zero internet,
 * zero dependency on Google Speech Services).
 */
object BrookVoiceEngine {
    private const val TAG = "BrookVoiceEngine"
    private const val SAMPLE_RATE = 16_000
    private const val MAX_SECONDS = 60
    private const val MAX_SAMPLES = SAMPLE_RATE * MAX_SECONDS

    enum class ModelState { UNLOADED, LOADING, READY, ERROR }

    @Volatile
    var modelState: ModelState = ModelState.UNLOADED
        private set

    @Volatile
    var modelError: String? = null
        private set

    private var recognizer: OfflineRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val modelExecutor = Executors.newSingleThreadExecutor()
    private val decodeExecutor = Executors.newSingleThreadExecutor()

    private val isRecordingFlag = AtomicBoolean(false)
    private val cancelRequested = AtomicBoolean(false)
    private var recordingThread: Thread? = null

    private val stateListeners = mutableSetOf<(ModelState, String?) -> Unit>()

    fun addModelStateListener(listener: (ModelState, String?) -> Unit) {
        synchronized(stateListeners) { stateListeners.add(listener) }
        mainHandler.post { listener(modelState, modelError) }
    }

    fun removeModelStateListener(listener: (ModelState, String?) -> Unit) {
        synchronized(stateListeners) { stateListeners.remove(listener) }
    }

    private fun notifyModelState(state: ModelState, error: String? = null) {
        modelState = state
        modelError = error
        val snapshot = synchronized(stateListeners) { stateListeners.toList() }
        mainHandler.post {
            snapshot.forEach { it(state, error) }
        }
    }

    /**
     * Loads the bundled Moonshine v2 Tiny English ONNX model asynchronously from APK assets.
     * Safe to call multiple times; subsequent calls are no-ops once loading or ready.
     */
    fun ensureModelLoaded(context: Context, onReady: (() -> Unit)? = null) {
        if (modelState == ModelState.READY && recognizer != null) {
            if (onReady != null) mainHandler.post { onReady() }
            return
        }
        val appContext = context.applicationContext
        if (modelState == ModelState.LOADING) {
            if (onReady != null) {
                lateinit var waiter: (ModelState, String?) -> Unit
                waiter = { st, _ ->
                    if (st == ModelState.READY) {
                        removeModelStateListener(waiter)
                        onReady()
                    } else if (st == ModelState.ERROR) {
                        removeModelStateListener(waiter)
                    }
                }
                addModelStateListener(waiter)
            }
            return
        }

        notifyModelState(ModelState.LOADING, null)
        modelExecutor.execute {
            try {
                val threads = max(2, min(4, Runtime.getRuntime().availableProcessors() / 2))
                val config = OfflineRecognizerConfig(
                    modelConfig = OfflineModelConfig(
                        moonshine = OfflineMoonshineModelConfig(
                            encoder = "model/encoder_model.ort",
                            mergedDecoder = "model/decoder_model_merged.ort",
                        ),
                        tokens = "model/tokens.txt",
                        numThreads = threads,
                        provider = "cpu",
                        debug = false,
                    )
                )
                recognizer = OfflineRecognizer(
                    assetManager = appContext.assets,
                    config = config,
                )
                notifyModelState(ModelState.READY, null)
                if (onReady != null) mainHandler.post { onReady() }
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to load Moonshine v2 model", t)
                notifyModelState(ModelState.ERROR, t.message ?: "Model initialization failed")
            }
        }
    }

    fun isRecording(): Boolean = isRecordingFlag.get()

    /**
     * Starts capturing 16 kHz mono PCM audio from the device microphone.
     * Streams live normalized RMS amplitude (0f..1f) to [onLevel] for waveform UI.
     * When [stopAndTranscribe] is called, transcribes offline and invokes [onFinal].
     */
    @SuppressLint("MissingPermission")
    fun startRecording(
        context: Context,
        onLevel: (Float) -> Unit,
        onTranscribing: () -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (isRecordingFlag.get()) return
        ensureModelLoaded(context)

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferBytes = max(minBuf * 2, SAMPLE_RATE / 5 * 2) // >= 200ms buffer

        val recorder = createAudioRecord(bufferBytes)
        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder?.release()
            mainHandler.post { onError("Microphone unavailable — check permission") }
            return
        }

        cancelRequested.set(false)
        isRecordingFlag.set(true)

        val thread = Thread({
            val pcmList = ArrayList<Short>(SAMPLE_RATE * 5)
            val chunk = ShortArray(1024) // ~64ms chunks
            try {
                recorder.startRecording()
                while (isRecordingFlag.get() && pcmList.size < MAX_SAMPLES) {
                    val read = recorder.read(chunk, 0, chunk.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val s = chunk[i]
                            pcmList.add(s)
                            val f = s / 32768.0
                            sumSq += f * f
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        val normalized = min(1f, sqrt(rms) * 2.4f)
                        mainHandler.post { onLevel(normalized) }
                    } else if (read < 0) {
                        break
                    }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "AudioRecord capture error", e)
            } finally {
                try {
                    recorder.stop()
                } catch (_: Throwable) {
                }
                try {
                    recorder.release()
                } catch (_: Throwable) {
                }
                isRecordingFlag.set(false)
            }

            if (cancelRequested.get()) {
                return@Thread
            }

            if (pcmList.size < SAMPLE_RATE / 4) { // < 250ms
                mainHandler.post { onError("Speak a little longer") }
                return@Thread
            }

            mainHandler.post { onTranscribing() }

            val samples = preprocessAudio(pcmList)
            decodeExecutor.execute {
                try {
                    // Wait briefly if model is still finishing cold load
                    var waited = 0
                    while (modelState == ModelState.LOADING && waited < 10_000) {
                        Thread.sleep(50)
                        waited += 50
                    }
                    val rec = recognizer
                    if (rec == null || modelState != ModelState.READY) {
                        val reason = modelError ?: "Voice model not ready"
                        mainHandler.post { onError(reason) }
                        return@execute
                    }

                    val stream = rec.createStream()
                    try {
                        stream.acceptWaveform(samples, SAMPLE_RATE)
                        rec.decode(stream)
                        val rawText = rec.getResult(stream).text.trim()
                        val cleaned = TranscriptCleaner.clean(rawText)
                        if (cleaned.isEmpty()) {
                            mainHandler.post { onError("No speech detected") }
                        } else {
                            mainHandler.post { onFinal(cleaned) }
                        }
                    } finally {
                        stream.release()
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "Transcription error", t)
                    mainHandler.post { onError("Transcription failed: ${t.message ?: "error"}") }
                }
            }
        }, "Brook-AudioCapture")

        recordingThread = thread
        thread.start()
    }

    /** Stops recording and triggers offline transcription of the captured audio. */
    fun stopAndTranscribe() {
        cancelRequested.set(false)
        isRecordingFlag.set(false)
    }

    /** Aborts recording immediately without transcribing. */
    fun cancelRecording() {
        cancelRequested.set(true)
        isRecordingFlag.set(false)
    }

    @SuppressLint("MissingPermission")
    private fun createAudioRecord(bufferBytes: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
        )
        for (src in sources) {
            try {
                val ar = AudioRecord(
                    src,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
                if (ar.state == AudioRecord.STATE_INITIALIZED) return ar
                ar.release()
            } catch (_: Throwable) {
            }
        }
        return null
    }

    /**
     * Applies a lightweight 80 Hz high-pass filter (removes AC hum & handling thumps)
     * and gentle peak normalization so quiet microphones transcribe accurately.
     */
    private fun preprocessAudio(pcm: ArrayList<Short>): FloatArray {
        val n = pcm.size
        val out = FloatArray(n)
        // First-order RC high-pass at ~80 Hz for 16 kHz sample rate (alpha ≈ 0.9695)
        val alpha = 0.9695f
        var prevIn = 0f
        var prevOut = 0f
        var peak = 0f

        for (i in 0 until n) {
            val x = pcm[i] / 32768f
            val y = alpha * (prevOut + x - prevIn)
            prevIn = x
            prevOut = y
            out[i] = y
            val a = abs(y)
            if (a > peak) peak = a
        }

        // Normalize quiet recordings gently up to 0.85 peak (max 6x gain to avoid amplifying silence)
        if (peak in 0.015f..0.7f) {
            val gain = min(6.0f, 0.85f / peak)
            for (i in 0 until n) {
                out[i] = max(-1f, min(1f, out[i] * gain))
            }
        }
        return out
    }
}
