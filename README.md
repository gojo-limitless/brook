# Brook

[![Build & Test Android APK](https://github.com/gojo-limitless/brook/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/gojo-limitless/brook/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-5BC8FA.svg)](LICENSE)

**Minimal, on-device floating-bubble English voice dictation & professional grammar polish for Android — powered by downloadable Moonshine v2 Tiny English (~30 MB) + optional Qwen 2.5 0.5B Grammar AI (~521 MB). Keeps your regular keyboard untouched.**

Tap the translucent light-blue bubble over any app, speak naturally, tap again — Brook transcribes 100% on your phone, cleans fillers & grammar into crisp professional English, and inserts straight at your cursor.

---

## Highlights

- **Translucent Sky-Blue Floating Bubble**: Sleek frosted glass mic bubble that snaps to the screen edge and leaves your regular keyboard (Gboard / Samsung Keyboard) completely free.
- **Lean APK + On-Demand Downloadable Models**:
  - **Voice Model (Moonshine v2 Tiny English, ~30 MB)**: Built-in punctuation & capitalization, fast on-device CPU inference.
  - **Instant Professional Cleaner (<1 ms, always on)**: Strips fillers & stutters, expands casual slang (*gonna → going to, wanna → want to*), fixes missing apostrophes, and formats spoken bullet lists.
  - **Optional Professional Grammar AI (Qwen 2.5 0.5B LiteRT, ~521 MB)**: Download, toggle ON/OFF, or delete anytime — rewrites broken English and rough spoken grammar into polished, presentable text on-device.
- **Direct Cursor Paste + Password Field Protection**: Optional strictly scoped Accessibility inserter (turn ON *"Use Brook Direct Paste"* only, leave *Shortcut* OFF so only one bubble appears). Explicitly refuses password fields.

---

## Install (Android 10+ · ARM64 / ARMv7)

1. Download **`Brook-0.3.0-android.apk`** from the **[Latest Release](https://github.com/gojo-limitless/brook/releases/latest)**.
2. Install the APK, open **Brook**, and tap **Download** on the **30 MB Voice Model** *(and optionally the 521 MB Professional Grammar AI)*.
3. Complete the 3-step permissions setup *(on Android 13–16, use the in-app **"Locked by Restricted Settings?"** link → App Info → ⋮ → Allow restricted settings)*.
4. Tap **Launch Floating Bubble** and dictate in any app!

---

## Verify Release Integrity

```bash
sha256sum -c SHA256SUMS.txt
gh attestation verify Brook-0.3.0-android.apk --repo gojo-limitless/brook
```

See [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md) for our permission audit map and threat model.

---

## License

[MIT](LICENSE)
