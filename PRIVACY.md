# Privacy Policy & Permission Audit

**Short version:** Brook processes your voice **100% on your Android phone**. It declares **zero `INTERNET` permission** in `AndroidManifest.xml`, meaning Android OS itself prevents Brook from ever sending audio, text, analytics, or telemetry off your device.

---

## 1. Zero Network Guarantee

- **No `INTERNET` permission**: Inspect [`app/src/main/AndroidManifest.xml`](app/src/main/AndroidManifest.xml) — `android.permission.INTERNET` is not requested.
- **Bundled Neural Model**: The quantized **Moonshine v2 Tiny English** speech model (~29.8 MB, MIT) is packaged directly inside the APK (`assets/model/`) and runs locally on your CPU via Sherpa-ONNX.
- **No Cloud, No Accounts, No Analytics**: Zero third-party SDKs, zero Firebase/Crashlytics, zero telemetry.
- **No Saved Audio**: Microphone PCM samples live strictly in memory during dictation and are discarded immediately after transcription.

---

## 2. Exact Permission Audit Map

Brook keeps your regular keyboard completely untouched and requests only the minimal permissions needed for the floating bubble and optional direct cursor paste:

| Permission | Required? | Why Brook Needs It | Exact File to Audit |
| :--- | :---: | :--- | :--- |
| `RECORD_AUDIO` | Yes | Captures 16 kHz voice audio **only** while you tap the mic to dictate. | [`BrookVoiceEngine.kt`](app/src/main/java/com/local/brook/BrookVoiceEngine.kt) |
| `SYSTEM_ALERT_WINDOW` | For Bubble | Draws the draggable Obsidian/Emerald floating bubble on top of other apps. | [`FloatingBubbleService.kt`](app/src/main/java/com/local/brook/FloatingBubbleService.kt) |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MICROPHONE` + `POST_NOTIFICATIONS` | For Bubble | Required by Android 14+ to keep the floating bubble alive and show an active microphone indicator notification. | [`FloatingBubbleService.kt`](app/src/main/java/com/local/brook/FloatingBubbleService.kt) |
| `BIND_ACCESSIBILITY_SERVICE` | **Optional** | Inserts dictated text directly at your cursor in any app when you finish speaking. **Never** logs keystrokes, **never** reads screen content in the background, and **explicitly refuses** password fields (`node.isPassword == true`). If left off, Brook simply copies your text to the clipboard instead. | [`BrookAccessibilityService.kt`](app/src/main/java/com/local/brook/BrookAccessibilityService.kt) |
| `INTERNET` | **NEVER** | **Not declared.** Android OS blocks all network access. | [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) |

---

## 3. Verify Yourself

```bash
# Verify APK checksum
sha256sum -c SHA256SUMS.txt

# Verify GitHub Sigstore build provenance
gh attestation verify Brook-0.2.0-android.apk --repo gojo-limitless/brook
```
