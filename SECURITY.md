# Security Policy

## Privacy Architecture
- **100% On-Device English Dictation**: Brook uses Android's on-device `SpeechRecognizer` (`createOnDeviceSpeechRecognizer` on Android 12+ with `EXTRA_PREFER_OFFLINE`) and a deterministic local Kotlin cleaner.
- **No Internet Permission**: Brook intentionally does **not** declare `android.permission.INTERNET` in `AndroidManifest.xml`, making cloud audio exfiltration impossible at the OS level.
- **No Cloud Backup**: `android:allowBackup="false"` is enforced in the manifest.

## Reporting a Vulnerability
If you discover a security or privacy issue, please open a private security advisory on GitHub or email `woq41lwa@duck.com`.
