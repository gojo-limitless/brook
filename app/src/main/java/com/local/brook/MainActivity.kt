package com.local.brook

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.local.brook.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        refreshPermissionStates()
        if (granted) {
            Toast.makeText(this, "Microphone ready", Toast.LENGTH_SHORT).show()
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        startBubbleServiceNow()
    }

    private val modelListener: (BrookVoiceEngine.ModelState, String?) -> Unit = { state, error ->
        when (state) {
            BrookVoiceEngine.ModelState.NOT_DOWNLOADED -> {
                binding.modelBadge.text = "↓ Download Model"
                binding.modelBadge.setTextColor(ContextCompat.getColor(this, R.color.amber))
            }
            BrookVoiceEngine.ModelState.LOADING -> {
                binding.modelBadge.text = "◌ Loading…"
                binding.modelBadge.setTextColor(ContextCompat.getColor(this, R.color.amber))
            }
            BrookVoiceEngine.ModelState.READY -> {
                binding.modelBadge.text = "● Offline Ready"
                binding.modelBadge.setTextColor(ContextCompat.getColor(this, R.color.sky_blue))
            }
            BrookVoiceEngine.ModelState.ERROR -> {
                binding.modelBadge.text = "✕ Model Error"
                binding.modelBadge.setTextColor(ContextCompat.getColor(this, R.color.recording_red))
                binding.statusText.text = error ?: "Model failed to load"
            }
        }
        refreshModelCards()
    }

    private val bubbleListener: (Boolean) -> Unit = { running ->
        updateBubbleButton(running)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.sandboxWaveform.barCount = 7

        // Load already-downloaded models cleanly on startup
        if (ModelManager.isVoiceModelDownloaded(this)) {
            BrookVoiceEngine.ensureModelLoaded(this)
        }

        binding.btnToggleBubble.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            if (FloatingBubbleService.isRunning) {
                stopService(Intent(this, FloatingBubbleService::class.java))
            } else {
                requestAndStartBubble()
            }
        }

        binding.btnVoiceModelAction.setOnClickListener {
            if (ModelManager.isDownloadingVoice) return@setOnClickListener
            if (ModelManager.isVoiceModelDownloaded(this)) {
                ModelManager.deleteVoiceModel(this)
                refreshModelCards()
                Toast.makeText(this, "Voice model deleted", Toast.LENGTH_SHORT).show()
            } else {
                startVoiceModelDownload()
            }
        }

        binding.btnPolishModelAction.setOnClickListener {
            if (ModelManager.isDownloadingPolish) return@setOnClickListener
            if (ModelManager.isPolishModelDownloaded(this)) {
                ModelManager.deletePolishModel(this)
                refreshModelCards()
                Toast.makeText(this, "Grammar AI deleted (~521 MB freed)", Toast.LENGTH_SHORT).show()
            } else {
                startPolishModelDownload()
            }
        }

        binding.switchPolishAI.setOnCheckedChangeListener { _, isChecked ->
            if (!ModelManager.isPolishModelDownloaded(this)) return@setOnCheckedChangeListener
            ModelManager.setPolishEnabled(this, isChecked)
            if (!isChecked) {
                LocalPolishEngine.unload()
            }
            refreshModelCards()
        }

        binding.btnPermMic.setOnClickListener {
            if (!hasMicPermission()) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                Toast.makeText(this, "Microphone already granted", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnPermOverlay.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Floating bubble permission already granted", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnPermAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnRestrictedHelp.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName"),
            )
            startActivity(intent)
        }

        binding.btnMic.setOnClickListener { view ->
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            if (BrookVoiceEngine.isRecording()) {
                BrookVoiceEngine.stopAndTranscribe()
            } else if (!ModelManager.isVoiceModelDownloaded(this)) {
                Toast.makeText(this, "Download the 30 MB voice model first", Toast.LENGTH_SHORT).show()
                startVoiceModelDownload()
            } else if (!hasMicPermission()) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                startSandboxRecording()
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

    override fun onStart() {
        super.onStart()
        BrookVoiceEngine.addModelStateListener(modelListener)
        FloatingBubbleService.addRunningListener(bubbleListener)
    }

    override fun onResume() {
        super.onResume()
        refreshModelCards()
        refreshPermissionStates()
        refreshWordCount()
        updateBubbleButton(FloatingBubbleService.isRunning)
    }

    override fun onStop() {
        BrookVoiceEngine.removeModelStateListener(modelListener)
        FloatingBubbleService.removeRunningListener(bubbleListener)
        super.onStop()
    }

    private fun startVoiceModelDownload() {
        binding.btnVoiceModelAction.isEnabled = false
        binding.btnVoiceModelAction.text = "…"
        binding.voiceModelProgress.visibility = View.VISIBLE
        binding.voiceModelProgress.progress = 0
        binding.voiceModelStatus.text = "Connecting…"

        ModelManager.downloadVoiceModel(
            context = this,
            onProgress = { pct, label ->
                binding.voiceModelProgress.progress = pct
                binding.voiceModelStatus.text = label
            },
            onComplete = {
                binding.voiceModelProgress.visibility = View.GONE
                binding.btnVoiceModelAction.isEnabled = true
                BrookVoiceEngine.ensureModelLoaded(this)
                refreshModelCards()
                Toast.makeText(this, "Voice model ready!", Toast.LENGTH_SHORT).show()
            },
            onError = { err ->
                binding.voiceModelProgress.visibility = View.GONE
                binding.btnVoiceModelAction.isEnabled = true
                binding.voiceModelStatus.text = "Failed: $err"
                refreshModelCards()
            },
        )
    }

    private fun startPolishModelDownload() {
        binding.btnPolishModelAction.isEnabled = false
        binding.btnPolishModelAction.text = "…"
        binding.polishModelProgress.visibility = View.VISIBLE
        binding.polishModelProgress.progress = 0
        binding.polishModelStatus.text = "Connecting…"

        ModelManager.downloadPolishModel(
            context = this,
            onProgress = { pct, label ->
                binding.polishModelProgress.progress = pct
                binding.polishModelStatus.text = label
            },
            onComplete = {
                binding.polishModelProgress.visibility = View.GONE
                binding.btnPolishModelAction.isEnabled = true
                refreshModelCards()
                Toast.makeText(this, "Professional Grammar AI enabled!", Toast.LENGTH_SHORT).show()
            },
            onError = { err ->
                binding.polishModelProgress.visibility = View.GONE
                binding.btnPolishModelAction.isEnabled = true
                binding.polishModelStatus.text = "Failed: $err"
                refreshModelCards()
            },
        )
    }

    private fun refreshModelCards() {
        val sky = ContextCompat.getColor(this, R.color.sky_blue)
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)
        val red = ContextCompat.getColor(this, R.color.recording_red)

        if (!ModelManager.isDownloadingVoice) {
            if (ModelManager.isVoiceModelDownloaded(this)) {
                binding.voiceModelStatus.text = "✓ Downloaded (~30 MB · On-device)"
                binding.voiceModelStatus.setTextColor(sky)
                binding.btnVoiceModelAction.text = "Delete"
                binding.btnVoiceModelAction.setTextColor(red)
            } else {
                binding.voiceModelStatus.text = "Required · ~30 MB download"
                binding.voiceModelStatus.setTextColor(secondary)
                binding.btnVoiceModelAction.text = "Download"
                binding.btnVoiceModelAction.setTextColor(sky)
            }
        }

        if (!ModelManager.isDownloadingPolish) {
            if (ModelManager.isPolishModelDownloaded(this)) {
                val enabled = ModelManager.isPolishEnabled(this)
                binding.switchPolishAI.visibility = View.VISIBLE
                binding.switchPolishAI.setOnCheckedChangeListener(null)
                binding.switchPolishAI.isChecked = enabled
                binding.switchPolishAI.setOnCheckedChangeListener { _, isChecked ->
                    ModelManager.setPolishEnabled(this, isChecked)
                    if (!isChecked) LocalPolishEngine.unload()
                    refreshModelCards()
                }
                binding.polishModelStatus.text = if (enabled) {
                    "✓ Active · Qwen 2.5 0.5B (~521 MB)"
                } else {
                    "Downloaded · Paused (using instant cleaner)"
                }
                binding.polishModelStatus.setTextColor(if (enabled) sky else secondary)
                binding.btnPolishModelAction.text = "Delete"
                binding.btnPolishModelAction.setTextColor(red)
            } else {
                binding.switchPolishAI.visibility = View.GONE
                binding.polishModelStatus.text = "Qwen 2.5 0.5B (~521 MB) · Rewrites broken grammar"
                binding.polishModelStatus.setTextColor(secondary)
                binding.btnPolishModelAction.text = "Download"
                binding.btnPolishModelAction.setTextColor(sky)
            }
        }
    }

    private fun startSandboxRecording() {
        binding.btnMic.setBackgroundResource(R.drawable.bg_mic_recording)
        binding.btnMic.setColorFilter(ContextCompat.getColor(this, R.color.recording_red))
        binding.sandboxWaveform.visibility = View.VISIBLE
        binding.sandboxWaveform.reset()
        binding.statusText.text = "Listening… Tap mic to finish"
        binding.statusText.setTextColor(ContextCompat.getColor(this, R.color.sky_blue))

        BrookVoiceEngine.startRecording(
            context = this,
            onLevel = { level ->
                binding.sandboxWaveform.pushLevel(level)
            },
            onTranscribing = { statusLabel ->
                binding.btnMic.setBackgroundResource(R.drawable.bg_mic_idle)
                binding.btnMic.setColorFilter(ContextCompat.getColor(this, R.color.sky_blue))
                binding.sandboxWaveform.visibility = View.INVISIBLE
                binding.statusText.text = statusLabel
                binding.statusText.setTextColor(ContextCompat.getColor(this, R.color.amber))
            },
            onFinal = { cleaned ->
                appendDictation(cleaned)
                copyToClipboard(cleaned)
                binding.statusText.text = "✓ Transcribed & copied"
                binding.statusText.setTextColor(ContextCompat.getColor(this, R.color.sky_blue))
            },
            onError = { err ->
                binding.btnMic.setBackgroundResource(R.drawable.bg_mic_idle)
                binding.btnMic.setColorFilter(ContextCompat.getColor(this, R.color.sky_blue))
                binding.sandboxWaveform.visibility = View.INVISIBLE
                binding.statusText.text = err
                binding.statusText.setTextColor(ContextCompat.getColor(this, R.color.recording_red))
            },
        )
    }

    private fun requestAndStartBubble() {
        if (!ModelManager.isVoiceModelDownloaded(this)) {
            Toast.makeText(this, "Download the 30 MB voice model first", Toast.LENGTH_SHORT).show()
            startVoiceModelDownload()
            return
        }
        if (!hasMicPermission()) {
            Toast.makeText(this, "Allow Microphone first (Step 1)", Toast.LENGTH_SHORT).show()
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow Floating Bubble overlay (Step 2)", Toast.LENGTH_SHORT).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                )
            )
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        startBubbleServiceNow()
    }

    private fun startBubbleServiceNow() {
        try {
            val intent = Intent(this, FloatingBubbleService::class.java)
            ContextCompat.startForegroundService(this, intent)
        } catch (t: Throwable) {
            Toast.makeText(
                this,
                "Could not start bubble: ${t.message ?: t.javaClass.simpleName}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun updateBubbleButton(running: Boolean) {
        if (running) {
            binding.bubbleStateLabel.text = "ACTIVE"
            binding.bubbleStateLabel.setTextColor(ContextCompat.getColor(this, R.color.sky_blue))
            binding.btnToggleBubble.text = "Hide Floating Bubble"
            binding.btnToggleBubble.setBackgroundColor(ContextCompat.getColor(this, R.color.obsidian_card_elevated))
            binding.btnToggleBubble.setTextColor(ContextCompat.getColor(this, R.color.recording_red))
        } else {
            binding.bubbleStateLabel.text = "OFF"
            binding.bubbleStateLabel.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            binding.btnToggleBubble.text = "Launch Floating Bubble"
            binding.btnToggleBubble.setBackgroundColor(ContextCompat.getColor(this, R.color.sky_blue))
            binding.btnToggleBubble.setTextColor(ContextCompat.getColor(this, R.color.obsidian_bg))
        }
    }

    private fun refreshPermissionStates() {
        val sky = ContextCompat.getColor(this, R.color.sky_blue)
        val primary = ContextCompat.getColor(this, R.color.text_primary)

        if (hasMicPermission()) {
            binding.btnPermMic.text = "✓  1. Microphone Ready"
            binding.btnPermMic.setTextColor(sky)
        } else {
            binding.btnPermMic.text = "1. Allow Microphone"
            binding.btnPermMic.setTextColor(primary)
        }

        if (Settings.canDrawOverlays(this)) {
            binding.btnPermOverlay.text = "✓  2. Floating Bubble Ready"
            binding.btnPermOverlay.setTextColor(sky)
        } else {
            binding.btnPermOverlay.text = "2. Allow Floating Bubble (Display Over Apps)"
            binding.btnPermOverlay.setTextColor(primary)
        }

        if (BrookAccessibilityService.isEnabled()) {
            binding.btnPermAccessibility.text = "✓  3. Direct Cursor Paste Active"
            binding.btnPermAccessibility.setTextColor(sky)
        } else {
            binding.btnPermAccessibility.text = "3. Enable Direct Cursor Paste (Optional)"
            binding.btnPermAccessibility.setTextColor(primary)
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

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
