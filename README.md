# Brook

[![Build & Test Android APK](https://github.com/gojo-limitless/brook/actions/workflows/build-apk.yml/badge.svg?branch=main)](https://github.com/gojo-limitless/brook/actions/workflows/build-apk.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-4CEB8F.svg)](LICENSE)

**Dead-simple, 100% on-device English voice dictation for Android — zero options, zero internet permission, ~3 MB APK.**

Brook is the minimalist Android sibling to **[Rill](https://github.com/gojo-limitless/rill)** (macOS & Ubuntu). Tap the emerald mic in any app (WhatsApp, Gmail, Slack, Chrome, Notes), speak naturally in English, and Brook strips filler words, fixes punctuation and stutters in `< 1 ms`, and types straight at your cursor.

---

## Why Use Brook?

Most mobile dictation apps require an account, charge **\$10–\$18/month**, send your voice to cloud servers, or bloat your phone with 150+ MB downloads and cluttered menus.

**Brook** keeps it ruthlessly simple:

- **Zero Internet Permission (`android.permission.INTERNET` is NOT requested)**: OS-enforced offline privacy — your voice physically cannot leave your phone.
- **No Options, No Clutter**: English-only, one emerald mic button, live partial preview, instant paste at cursor.
- **Sub-Millisecond Local Cleanup (`< 1 ms`)**: Automatically strips spoken fillers (*um, uh, er, basically, you know*), collapses stutters (*"the the"* → *"the"*), handles quick self-corrections (*"Tuesday no wait Thursday"*), formats spoken lists (*"first..., second..., third..."*) into clean bullets, and fixes capitalization & punctuation.
- **Tiny ~3 MB APK**: Zero heavy model bloat, instant cold start, negligible battery drain.
- **System-Wide Voice Keyboard + Companion Pad**: Dictate directly inside any Android app via the Brook keyboard, or test/copy straight from the app with a persistent all-time word counter.

---

## How Brook Compares

| Feature | **Brook** | **Gboard Voice** | **Otter.ai / Wispr Mobile** | **Offline Whisper Android Apps** |
| :--- | :---: | :---: | :---: | :---: |
| **Zero Internet Permission** | ✅ **OS-enforced offline** | ❌ Full network access | ❌ Cloud-only | ⚠️ Often requests network |
| **Price & License** | ✅ **Free · MIT** | ⚠️ Proprietary | ❌ Subscription (\$10–\$17/mo) | ✅ Free / Open-source |
| **APK Size & Footprint** | ✅ **~3 MB** | ~120 MB+ | ~100 MB+ | ❌ 80–300 MB (bundled weights) |
| **Direct Cursor Dictation (IME)** | ✅ Any Android app | ✅ Yes | ❌ Mostly in-app / clipboard | ⚠️ Often clipboard-only |
| **Instant Filler & List Cleanup** | ✅ `< 1 ms` deterministic | ❌ Raw transcript | ✅ Cloud AI | ❌ Raw transcript |
| **Zero-Options Simplicity** | ✅ Single mic, zero menus | ⚠️ Complex keyboard | ⚠️ Accounts & workspaces | ⚠️ Model/thread settings |
| **Verifiable Releases** | ✅ GitHub Actions + `SHA256SUMS.txt` | ❌ Closed | ❌ Closed | ⚠️ Varies |

---

## Install (Android 10+ / API 29+)

1. Download **`Brook-0.1.0-android.apk`** from the **[Latest Release](https://github.com/gojo-limitless/brook/releases/latest)** on your Android phone.
2. Open the `.apk` file to install *(enable "Install unknown apps" for your browser if prompted)*.
3. Open **Brook** once:
   - Tap **1. Allow Microphone**
   - Tap **2. Enable Brook Keyboard** and toggle **Brook Voice** ON
4. In any app (WhatsApp, Gmail, Notes, Slack), tap Android's **keyboard switcher** icon → pick **Brook Voice** → tap the emerald mic and speak!

---

## Security & Privacy

- **No `INTERNET` Permission**: Verified directly in [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml).
- **No Cloud Backup**: `android:allowBackup="false"`.
- **100% On-Device**: Uses Android 12+ `createOnDeviceSpeechRecognizer` (`EXTRA_PREFER_OFFLINE`) + local Kotlin `TranscriptCleaner`.
- **Automated CI & Checksums**: Every release APK is built transparently via GitHub Actions with JUnit tests and `SHA256SUMS.txt`. See [SECURITY.md](SECURITY.md).

---

## License

[MIT](LICENSE)
