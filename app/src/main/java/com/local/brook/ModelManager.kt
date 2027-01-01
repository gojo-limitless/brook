package com.local.brook

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream

/**
 * Manages on-demand local model downloads and storage inside context.filesDir/models/.
 * - Voice Model: Moonshine v2 Tiny English (~30 MB, MIT)
 * - Optional Grammar Polish AI: Qwen 2.5 0.5B Instruct LiteRT (~521 MB, Apache 2.0)
 *
 * Network is ONLY touched when the user explicitly taps Download.
 */
object ModelManager {
    private const val PREFS = "brook_prefs"
    private const val KEY_POLISH_ENABLED = "ai_polish_enabled"

    const val MOONSHINE_ZIP_URL =
        "https://github.com/gojo-limitless/brook/releases/download/v0.3.0/moonshine-v2-tiny-en.zip"

    const val QWEN_TASK_URL =
        "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val dlExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    var isDownloadingVoice: Boolean = false
        private set

    @Volatile
    var isDownloadingPolish: Boolean = false
        private set

    fun moonshineDir(context: Context): File = File(context.filesDir, "models/moonshine")
    fun moonshineEncoder(context: Context): File = File(moonshineDir(context), "encoder_model.ort")
    fun moonshineDecoder(context: Context): File = File(moonshineDir(context), "decoder_model_merged.ort")
    fun moonshineTokens(context: Context): File = File(moonshineDir(context), "tokens.txt")

    fun isVoiceModelDownloaded(context: Context): Boolean {
        val enc = moonshineEncoder(context)
        val dec = moonshineDecoder(context)
        val tok = moonshineTokens(context)
        return enc.isFile && enc.length() > 1_000_000L &&
            dec.isFile && dec.length() > 1_000_000L &&
            tok.isFile && tok.length() > 100L
    }

    fun qwenModelFile(context: Context): File =
        File(context.filesDir, "models/qwen2.5-0.5b-instruct-q8.task")

    fun isPolishModelDownloaded(context: Context): Boolean {
        val f = qwenModelFile(context)
        return f.isFile && f.length() > 100_000_000L
    }

    fun isPolishEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_POLISH_ENABLED, false) && isPolishModelDownloaded(context)
    }

    fun setPolishEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_POLISH_ENABLED, enabled)
            .apply()
    }

    fun deleteVoiceModel(context: Context) {
        BrookVoiceEngine.unloadModel()
        moonshineDir(context).deleteRecursively()
    }

    fun deletePolishModel(context: Context) {
        LocalPolishEngine.unload()
        setPolishEnabled(context, false)
        qwenModelFile(context).delete()
    }

    fun downloadVoiceModel(
        context: Context,
        onProgress: (percent: Int, label: String) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (isDownloadingVoice) return
        val appCtx = context.applicationContext
        isDownloadingVoice = true

        dlExecutor.execute {
            val tmpZip = File(appCtx.cacheDir, "moonshine-v2-tiny-en.zip.tmp")
            val targetDir = moonshineDir(appCtx)
            try {
                downloadToFile(MOONSHINE_ZIP_URL, tmpZip) { pct, mbDone, mbTotal ->
                    val label = if (mbTotal > 0) {
                        "Downloading voice model… $pct% (${mbDone}/${mbTotal} MB)"
                    } else {
                        "Downloading voice model… ${mbDone} MB"
                    }
                    mainHandler.post { onProgress(pct, label) }
                }

                mainHandler.post { onProgress(98, "Extracting voice model…") }
                if (targetDir.exists()) targetDir.deleteRecursively()
                targetDir.mkdirs()

                val canonicalDest = targetDir.canonicalPath + File.separator
                ZipInputStream(BufferedInputStream(tmpZip.inputStream())).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val baseName = File(entry.name).name
                            if (baseName in setOf("encoder_model.ort", "decoder_model_merged.ort", "tokens.txt")) {
                                val outFile = File(targetDir, baseName)
                                if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                                    throw SecurityException("Invalid zip entry path")
                                }
                                FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                tmpZip.delete()

                if (!isVoiceModelDownloaded(appCtx)) {
                    throw IllegalStateException("Downloaded voice model archive was incomplete")
                }

                isDownloadingVoice = false
                mainHandler.post { onComplete() }
            } catch (t: Throwable) {
                tmpZip.delete()
                isDownloadingVoice = false
                mainHandler.post { onError(t.message ?: "Voice model download failed") }
            }
        }
    }

    fun downloadPolishModel(
        context: Context,
        onProgress: (percent: Int, label: String) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit,
    ) {
        if (isDownloadingPolish) return
        val appCtx = context.applicationContext
        isDownloadingPolish = true

        dlExecutor.execute {
            val finalFile = qwenModelFile(appCtx)
            finalFile.parentFile?.mkdirs()
            val tmpFile = File(finalFile.parentFile, "${finalFile.name}.tmp")
            try {
                downloadToFile(QWEN_TASK_URL, tmpFile) { pct, mbDone, mbTotal ->
                    val label = if (mbTotal > 0) {
                        "Downloading Grammar AI… $pct% (${mbDone}/${mbTotal} MB)"
                    } else {
                        "Downloading Grammar AI… ${mbDone} MB"
                    }
                    mainHandler.post { onProgress(pct, label) }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }

                if (!isPolishModelDownloaded(appCtx)) {
                    throw IllegalStateException("Downloaded Grammar AI file was incomplete")
                }

                setPolishEnabled(appCtx, true)
                isDownloadingPolish = false
                mainHandler.post { onComplete() }
            } catch (t: Throwable) {
                tmpFile.delete()
                isDownloadingPolish = false
                mainHandler.post { onError(t.message ?: "Grammar AI download failed") }
            }
        }
    }

    private fun downloadToFile(
        urlString: String,
        dest: File,
        onProgress: (percent: Int, mbDone: Int, mbTotal: Int) -> Unit,
    ) {
        var currentUrl = urlString
        var conn: HttpURLConnection? = null
        var redirects = 0

        while (redirects < 6) {
            val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Brook-Android/0.3.0")
            }
            val code = c.responseCode
            if (code in 301..308) {
                val loc = c.getHeaderField("Location") ?: throw IllegalStateException("Redirect missing Location")
                c.disconnect()
                currentUrl = URL(URL(currentUrl), loc).toString()
                redirects++
            } else if (code == HttpURLConnection.HTTP_OK) {
                conn = c
                break
            } else {
                c.disconnect()
                throw IllegalStateException("Download failed (HTTP $code)")
            }
        }

        val activeConn = conn ?: throw IllegalStateException("Too many redirects")
        try {
            val totalBytes = activeConn.contentLengthLong
            val mbTotal = if (totalBytes > 0) (totalBytes / (1024 * 1024)).toInt() else -1
            var downloaded = 0L
            var lastReportedPct = -1

            BufferedInputStream(activeConn.inputStream).use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        downloaded += n
                        val pct = if (totalBytes > 0) ((downloaded * 100) / totalBytes).toInt() else 0
                        if (pct != lastReportedPct) {
                            lastReportedPct = pct
                            onProgress(pct.coerceIn(0, 99), (downloaded / (1024 * 1024)).toInt(), mbTotal)
                        }
                    }
                }
            }
        } finally {
            activeConn.disconnect()
        }
    }
}
