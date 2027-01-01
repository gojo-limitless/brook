# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy issue in **Brook**, please report it privately via **GitHub Private Vulnerability Reporting**:
1. Go to the [Security Advisories](https://github.com/gojo-limitless/brook/security/advisories) tab.
2. Click **"Report a vulnerability"**.

---

## Security Architecture

- **100% On-Device Inference**: Voice recognition (**Moonshine v2 Tiny English**, MIT) and optional professional grammar polishing (**Qwen 2.5 0.5B Instruct LiteRT**, Apache 2.0) run strictly on your device. `INTERNET` is only invoked when you explicitly tap Download in [`ModelManager.kt`](app/src/main/java/com/local/brook/ModelManager.kt) (with Zip-Slip path traversal protection).
- **No Backup Leakage**: `android:allowBackup="false"` prevents local preferences from being synced to cloud backups.
- **Scoped Accessibility Service**: [`BrookAccessibilityService.kt`](app/src/main/java/com/local/brook/BrookAccessibilityService.kt) has an empty `onAccessibilityEvent`, never monitors keystrokes or screen content, and hard-blocks password fields (`focused.isPassword`).
- **Verifiable Releases**: Every APK is built transparently in GitHub Actions with `SHA256SUMS.txt` and **Sigstore build provenance** (`actions/attest-build-provenance`).
- **Transparent Development**: Built with human-led architecture and AI-assisted implementation (Gemini Neon / Carbon), gated by automated unit tests and Sigstore provenance on every release.
