package com.local.brook

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.local.brook.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var voiceEngine: OnDeviceVoiceEngine

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        updatePermissionButton()
        if (granted) {
            Toast.makeText(this, "Microphone ready", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        voiceEngine = OnDeviceVoiceEngine(
            context = this,
            onPartial = { partial ->
                binding.statusText.text = partial
            },
            onFinal = { cleaned ->
                appendDictation(cleaned)
                copyToClipboard(cleaned)
                binding.statusText.text = "Copied & inserted"
            },
            onError = { err ->
                binding.statusText.text = err
            },
            onStateChanged = { listening ->
                binding.btnMic.setBackgroundResource(
                    if (listening) R.drawable.bg_mic_recording else R.drawable.bg_mic_idle
                )
                if (listening) {
                    binding.statusText.text = getString(R.string.listening)
                }
            }
        )

        binding.btnMicPermission.setOnClickListener {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        binding.btnEnableKeyboard.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }

        binding.btnMic.setOnClickListener {
            if (voiceEngine.isActive()) {
                voiceEngine.stopListening()
            } else if (hasMicPermission()) {
                voiceEngine.startListening()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        binding.btnCopy.setOnClickListener {
            val txt = binding.transcriptEdit.text?.toString().orEmpty().trim()
            if (txt.isNotEmpty()) {
                copyToClipboard(txt)
                Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnClear.setOnClickListener {
            binding.transcriptEdit.setText("")
            binding.statusText.text = getString(R.string.tap_to_speak)
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionButton()
        refreshWordCount()
    }

    override fun onDestroy() {
        voiceEngine.stopListening()
        super.onDestroy()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun updatePermissionButton() {
        if (hasMicPermission()) {
            binding.btnMicPermission.text = "✓ Mic Ready"
        } else {
            binding.btnMicPermission.text = getString(R.string.step_mic)
        }
    }

    private fun appendDictation(cleaned: String) {
        val current = binding.transcriptEdit.text?.toString().orEmpty()
        val updated = if (current.isBlank()) cleaned else "$current\n$cleaned"
        binding.transcriptEdit.setText(updated)
        binding.transcriptEdit.setSelection(updated.length)

        val added = cleaned.split(Regex("""\s+""")).count { it.isNotBlank() }
        if (added > 0) {
            val prefs = getSharedPreferences("brook_prefs", Context.MODE_PRIVATE)
            val total = prefs.getInt("lifetime_words", 0) + added
            prefs.edit().putInt("lifetime_words", total).apply()
            refreshWordCount()
        }
    }

    private fun refreshWordCount() {
        val prefs = getSharedPreferences("brook_prefs", Context.MODE_PRIVATE)
        val total = prefs.getInt("lifetime_words", 0)
        binding.wordCountText.text = "%,d words all-time".format(total)
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Brook Dictation", text))
    }
}
