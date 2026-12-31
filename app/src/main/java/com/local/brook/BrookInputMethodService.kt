package com.local.brook

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * Minimal, zero-option Android Voice Keyboard (IME).
 * Tap the emerald mic in any app -> speak English -> cleaned text types straight at your cursor.
 */
class BrookInputMethodService : InputMethodService() {

    private var statusText: TextView? = null
    private var micButton: ImageButton? = null
    private var voiceEngine: OnDeviceVoiceEngine? = null

    override fun onCreateInputView(): View {
        val view = layoutInflater.inflate(R.layout.ime_view, null)
        statusText = view.findViewById(R.id.imeStatusText)
        micButton = view.findViewById(R.id.btnImeMic)

        val btnSwitch = view.findViewById<ImageButton>(R.id.btnSwitchKeyboard)
        val btnBackspace = view.findViewById<ImageButton>(R.id.btnBackspace)

        voiceEngine = OnDeviceVoiceEngine(
            context = this,
            onPartial = { partial ->
                statusText?.text = partial
            },
            onFinal = { cleaned ->
                commitDictatedText(cleaned)
                statusText?.text = getString(R.string.tap_to_speak)
            },
            onError = { err ->
                statusText?.text = err
            },
            onStateChanged = { listening ->
                micButton?.setBackgroundResource(
                    if (listening) R.drawable.bg_mic_recording else R.drawable.bg_mic_idle
                )
                if (listening) {
                    statusText?.text = getString(R.string.listening)
                }
            }
        )

        micButton?.setOnClickListener {
            if (voiceEngine?.isActive() == true) {
                voiceEngine?.stopListening()
            } else {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    statusText?.text = "Open Brook app once to allow Microphone"
                    return@setOnClickListener
                }
                voiceEngine?.startListening()
            }
        }

        btnSwitch.setOnClickListener {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }

        btnBackspace.setOnClickListener {
            currentInputConnection?.deleteSurroundingText(1, 0)
        }

        return view
    }

    private fun commitDictatedText(text: String) {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val needsSpace = before.isNotEmpty() && !before.last().isWhitespace()
        ic.commitText(if (needsSpace) " $text" else text, 1)

        // Increment persistent all-time word counter
        val added = text.split(Regex("""\s+""")).count { it.isNotBlank() }
        if (added > 0) {
            val prefs = getSharedPreferences("brook_prefs", Context.MODE_PRIVATE)
            val total = prefs.getInt("lifetime_words", 0) + added
            prefs.edit().putInt("lifetime_words", total).apply()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        voiceEngine?.stopListening()
    }

    override fun onDestroy() {
        voiceEngine?.stopListening()
        super.onDestroy()
    }
}
