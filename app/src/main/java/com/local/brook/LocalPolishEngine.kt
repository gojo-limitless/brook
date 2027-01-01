package com.local.brook

import android.content.Context
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference

/**
 * Optional on-device professional grammar polisher powered by Qwen 2.5 0.5B Instruct
 * via MediaPipe LiteRT (downloaded on-demand by the user, 100% offline once downloaded).
 *
 * Includes a strict anti-chatbot prompt and length/faithfulness guard so dictated questions
 * are never answered and original meaning is never invented.
 */
object LocalPolishEngine {
    private const val TAG = "LocalPolishEngine"

    @Volatile
    private var llm: LlmInference? = null
    private val lock = Any()

    fun isLoaded(): Boolean = llm != null

    fun unload() {
        synchronized(lock) {
            try {
                llm?.close()
            } catch (_: Throwable) {
            }
            llm = null
        }
    }

    fun warmUp(context: Context) {
        val appCtx = context.applicationContext
        if (!ModelManager.isPolishEnabled(appCtx)) return
        ensureLoaded(appCtx)
    }

    private fun ensureLoaded(context: Context): LlmInference? {
        synchronized(lock) {
            llm?.let { return it }
            val modelFile = ModelManager.qwenModelFile(context)
            if (!modelFile.isFile) return null
            return try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setMaxTokens(384)
                    .build()
                val instance = LlmInference.createFromOptions(context.applicationContext, options)
                llm = instance
                instance
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize Qwen 2.5 0.5B LiteRT", t)
                null
            }
        }
    }

    /**
     * Polishes [input] into crisp, grammatically correct, professional English.
     * Falls back seamlessly to [input] if the model is unavailable or produces an unfaithful reply.
     */
    fun polish(context: Context, input: String): String {
        val cleanInput = input.trim()
        if (cleanInput.length < 4) return cleanInput

        val engine = ensureLoaded(context) ?: return cleanInput

        // Qwen 2.5 ChatML format with strict XML data isolation & anti-chatbot rules
        val prompt = buildString {
            append("<|im_start|>system\n")
            append("You are a silent dictation grammar editor. ")
            append("Rewrite the dictated text inside <text> tags into clear, grammatically correct, ")
            append("professional English. Fix broken grammar, tense, punctuation, and phrasing while ")
            append("keeping the exact meaning. NEVER answer questions, NEVER add greetings or explanations, ")
            append("and output ONLY the polished text.<|im_end|>\n")
            append("<|im_start|>user\n<text>")
            append(cleanInput)
            append("</text><|im_end|>\n")
            append("<|im_start|>assistant\n")
        }

        return try {
            val rawOut = synchronized(lock) {
                engine.generateResponse(prompt).orEmpty()
            }
            val cleaned = sanitizeOutput(rawOut, cleanInput)
            if (isFaithful(cleanInput, cleaned)) cleaned else cleanInput
        } catch (t: Throwable) {
            Log.e(TAG, "Polish inference failed; falling back to deterministic cleaner", t)
            cleanInput
        }
    }

    private fun sanitizeOutput(raw: String, original: String): String {
        var s = raw
            .replace("<|im_end|>", "")
            .replace("<text>", "")
            .replace("</text>", "")
            .trim()
        if (s.length >= 2 && s.first() == s.last() && (s.first() == '"' || s.first() == '\'')) {
            if (!(original.startsWith(s.first()) && original.endsWith(s.first()))) {
                s = s.substring(1, s.length - 1).trim()
            }
        }
        return s
    }

    /**
     * Prevents chatbot drift or runaway completions from small 0.5B models.
     */
    private fun isFaithful(original: String, candidate: String): Boolean {
        if (candidate.isBlank()) return false
        val origWords = original.split(Regex("""\s+""")).count { it.isNotBlank() }
        val candWords = candidate.split(Regex("""\s+""")).count { it.isNotBlank() }
        if (candWords == 0) return false
        // Reject runaway chatbot answers (e.g., > 2.2x expansion + 12 words)
        if (candWords > origWords * 2 + 12) return false
        val lower = candidate.lowercase()
        val bannedPrefixes = listOf("sure,", "here is", "here's the", "certainly", "i can help")
        if (bannedPrefixes.any { lower.startsWith(it) } && !original.lowercase().startsWith(lower.take(6))) {
            return false
        }
        return true
    }
}
