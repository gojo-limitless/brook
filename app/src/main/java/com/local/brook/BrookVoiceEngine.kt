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
 * 100% on-device English voice engine powered by Sherpa-ONNX + downloadable
 * Moonshine v2 Tiny English (~30 MB, stored in context.filesDir/models/moonshine/).
 * Optionally runs LocalPolishEngine (Qwen 2.5 0.5B LiteRT) for professional grammar polish.
 */
object BrookVoiceEngine {
    private const val TAG = "BrookVoiceEngine"
    private const val SAMPLE_RATE = 16_000
    private const val MAX_SECONDS = 60
    private const val MAX_SAMPLES = SAMPLE_RATE * MAX_SECONDS

    enum class ModelState { NOT_DOWNLOADED, LOADING, READY, ERROR }

    @Volatile
    var modelState: ModelState = ModelState.NOT_DOWNLOADED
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

    fun unloadModel() {
        modelExecutor.execute {
            try {
                recognizer?.release()
            } catch (_: Throwable) {
            }
            recognizer = null
            notifyModelState(ModelState.NOT_DOWNLOADED, null)
        }
    }

    /**
     * Loads the downloaded Moonshine v2 Tiny English ONNX model from local app storage.
     */
    fun ensureModelLoaded(context: Context, onReady: (() -> Unit)? = null) {
        val appContext = context.applicationContext
        if (!ModelManager.isVoiceModelDownloaded(appContext)) {
            notifyModelState(ModelState.NOT_DOWNLOADED, null)
            return
        }
        if (modelState == ModelState.READY && recognizer != null) {
            if (onReady != null) mainHandler.post { onReady() }
            return
        }
        if (modelState == ModelState.LOADING) {
            if (onReady != null) {
                lateinit var waiter: (ModelState, String?) -> Unit
                waiter = { st, _ ->
                    if (st == ModelState.READY) {
                        removeModelStateListener(waiter)
                        onReady()
                    } else if (st == ModelState.ERROR || st == ModelState.NOT_DOWNLOADED) {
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
                            encoder = ModelManager.moonshineEncoder(appContext).absolutePath,
                            mergedDecoder = ModelManager.moonshineDecoder(appContext).absolutePath,
                        ),
                        tokens = ModelManager.moonshineTokens(appContext).absolutePath,
                        numThreads = threads,
                        provider = "cpu",
                        debug = false,
                    )
                )
                recognizer = OfflineRecognizer(
                    assetManager = null,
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

    @SuppressLint("MissingPermission")
    fun startRecording(
        context: Context,
        onLevel: (Float) -> Unit,
        onTranscribing: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        val appContext = context.applicationContext
        if (isRecordingFlag.get()) return
        if (!ModelManager.isVoiceModelDownloaded(appContext)) {
            mainHandler.post { onError("Open Brook to download the 30 MB voice model first") }
            return
        }
        ensureModelLoaded(appContext)

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        val bufferBytes = max(minBuf * 2, SAMPLE_RATE / 5 * 2)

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
            val chunk = ShortArray(1024)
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

            if (cancelRequested.get()) return@Thread

            if (pcmList.size < SAMPLE_RATE / 4) {
                mainHandler.post { onError("Speak a little longer") }
                return@Thread
            }

            mainHandler.post { onTranscribing("Transcribing…") }

            val samples = preprocessAudio(pcmList)
            decodeExecutor.execute {
                try {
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
                    val rawText = try {
                        stream.acceptWaveform(samples, SAMPLE_RATE)
                        rec.decode(stream)
                        rec.getResult(stream).text.trim()
                    } finally {
                        stream.release()
                    }

                    val ruleCleaned = TranscriptCleaner.clean(rawText)
                    if (ruleCleaned.isEmpty()) {
                        mainHandler.post { onError("No speech detected") }
                        return@execute
                    }

                    // Optional Option 2: On-device Qwen 2.5 0.5B professional grammar polish
                    val finalText = if (ModelManager.isPolishEnabled(appContext)) {
                        mainHandler.post { onTranscribing("Polishing…") }
                        LocalPolishEngine.polish(appContext, ruleCleaned)
                    } else {
                        ruleCleaned
                    }

                    mainHandler.post { onFinal(finalText) }
                } catch (t: Throwable) {
                    Log.e(TAG, "Transcription error", t)
                    mainHandler.post { onError("Transcription failed: ${t.message ?: "error"}") }
                }
            }
        }, "Brook-AudioCapture")

        recordingThread = thread
        thread.start()
    }

    fun stopAndTranscribe() {
        cancelRequested.set(false)
        isRecordingFlag.set(false)
    }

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

    private fun preprocessAudio(pcm: ArrayList<Short>): FloatArray {
        val n = pcm.size
        val out = FloatArray(n)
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

        if (peak in 0.015f..0.7f) {
            val gain = min(6.0f, 0.85f / peak)
            for (i in 0 until n) {
                out[i] = max(-1f, min(1f, out[i] * gain))
            }
        }
        return out
    }
}
