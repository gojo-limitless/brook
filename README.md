# Brook

[![Build & Test Android APK](https://github.com/gojo-limitless/brook/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/gojo-limitless/brook/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-4CEB8F.svg)](LICENSE)

**Minimal, 100% offline floating-bubble English voice dictation for Android — powered by bundled Moonshine v2 Tiny English + Sherpa-ONNX. Zero internet permission, keeps your regular keyboard untouched.**

Tap the floating Obsidian & Emerald bubble over any app, speak naturally, tap again — Brook transcribes 100% on your phone's CPU, strips filler words and stutters, fixes punctuation, and inserts straight at your cursor.

---

## Why Brook?

- **Self-Contained Offline Engine (Bundled Moonshine v2 Tiny)**: No *"could not find model"* errors, no Google Speech Services dependency, and works on every Android phone (Pixel, Samsung, OnePlus, Nothing, Xiaomi, GrapheneOS).
- **Floating Bubble — Keeps Your Keyboard Free**: Uses a sleek, draggable Obsidian Dynamic Island bubble that snaps to the screen edge instead of replacing Gboard or Samsung Keyboard.
- **Live Real-Time Audio Waveform**: Instant visual feedback as you speak (`Listening…` → `Transcribing…` → `✓ Inserted`), plus an in-app Try-It sandbox.
- **Direct Cursor Paste + Password Field Protection**: Optional strictly scoped Accessibility inserter drops text right where your cursor is — never logs keystrokes, never runs in the background, and explicitly refuses password fields.
- **Zero `INTERNET` Permission**: Enforced by Android OS itself. See [PRIVACY.md](PRIVACY.md) for the exact permission audit map.

---

## Install (Android 10+ · ARM64 / ARMv7)

1. Download **`Brook-0.2.0-android.apk`** from the **[Latest Release](https://github.com/gojo-limitless/brook/releases/latest)**.
2. Install the APK on your Android device (allow *"Install unknown apps"* if prompted).
3. Open **Brook** and complete the quick 3-step setup:
   - **1. Allow Microphone** *(required — records only when you tap)*
   - **2. Allow Floating Bubble** *(Display over other apps)*
   - **3. Enable Direct Cursor Paste** *(optional — otherwise Brook copies cleanly to clipboard)*
4. Tap **Launch Floating Bubble** and dictate in WhatsApp, Slack, Gmail, Notes, or any app!

---

## Verify Release Integrity

```bash
sha256sum -c SHA256SUMS.txt
gh attestation verify Brook-0.2.0-android.apk --repo gojo-limitless/brook
```

See [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md) for full details.

---

## License

[MIT](LICENSE)
