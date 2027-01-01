# Privacy Policy & Permission Audit

**Short version:** Brook processes all voice and text **100% on your Android phone**. Zero audio, zero transcripts, zero analytics, and zero crash reports ever leave your device.

---

## 1. The Only Network Connections Brook Ever Makes

During dictation, Brook makes **zero** network requests — you can turn Airplane Mode on and dictate offline indefinitely.

`android.permission.INTERNET` is used **only** when you explicitly tap **Download** inside the **On-Device AI Models** card:
1. **Voice Model (`~30 MB`)**: Downloads `moonshine-v2-tiny-en.zip` from `github.com/gojo-limitless/brook/releases` into private app storage.
2. **Optional Grammar Polish AI (`~521 MB`)**: Downloads `Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task` from `huggingface.co/litert-community/Qwen2.5-0.5B-Instruct`.

Both models can be deleted in one tap anytime.

---

## 2. Exact Permission Audit Map

| Permission | Required? | Why Brook Needs It | Exact File to Audit |
| :--- | :---: | :--- | :--- |
| `INTERNET` | Model Downloads Only | Downloads on-device AI models **only** when you tap Download. Never touched during dictation. | [`ModelManager.kt`](app/src/main/java/com/local/brook/ModelManager.kt) |
| `RECORD_AUDIO` | Yes | Captures 16 kHz voice audio **only** while you tap the mic to dictate. PCM buffers stay in memory and are discarded immediately after transcription. | [`BrookVoiceEngine.kt`](app/src/main/java/com/local/brook/BrookVoiceEngine.kt) |
| `SYSTEM_ALERT_WINDOW` | For Bubble | Draws the translucent light-blue floating bubble on top of other apps. | [`FloatingBubbleService.kt`](app/src/main/java/com/local/brook/FloatingBubbleService.kt) |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` + `POST_NOTIFICATIONS` | For Bubble | Required by Android 14+ to keep the floating bubble alive and show an active microphone indicator notification. | [`FloatingBubbleService.kt`](app/src/main/java/com/local/brook/FloatingBubbleService.kt) |
| `BIND_ACCESSIBILITY_SERVICE` | **Optional** | Inserts dictated text directly at your cursor in any app when you finish speaking. Turn ON **"Use Brook Direct Paste"** only (leave Shortcut OFF). **Never** logs keystrokes, **never** reads screen content in the background, and **explicitly refuses** password fields (`node.isPassword == true`). | [`BrookAccessibilityService.kt`](app/src/main/java/com/local/brook/BrookAccessibilityService.kt) |

---

## 3. Verify Yourself

```bash
sha256sum -c SHA256SUMS.txt
gh attestation verify Brook-0.3.0-android.apk --repo gojo-limitless/brook
```
