<div align="center">

<svg width="96" height="96" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg">
  <rect x="6" y="6" width="96" height="96" rx="26" fill="#00C9B7"/>
  <path d="M36 28H59C69 28 75 34 75 43C75 49 71 54 65 56C73 58 78 64 78 72C78 82 70 88 59 88H36V28ZM49 49H57C61 49 63 46 63 43C63 39 61 37 57 37H49V49ZM49 78H58C63 78 66 75 66 71C66 67 63 64 58 64H49V78Z" fill="#FFFFFF"/>
</svg>

# Blik

**Signal-grade privacy with Telegram-grade polish.**

[![Android CI](https://github.com/blik-app/blik/actions/workflows/android-ci.yml/badge.svg)](https://github.com/blik-app/blik/actions/workflows/android-ci.yml)
[![Release](https://github.com/blik-app/blik/actions/workflows/android-release.yml/badge.svg)](https://github.com/blik-app/blik/actions/workflows/android-release.yml)
[![Latest Release](https://img.shields.io/github/v/release/blik-app/blik?color=00C9B7&label=Latest%20APK)](https://github.com/blik-app/blik/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/blik-app/blik/total?color=14D6C0)](https://github.com/blik-app/blik/releases)
[![License: AGPL-3.0](https://img.shields.io/badge/License-AGPL%203.0-00C9B7.svg)](LICENSE)

</div>

---

## Why Blik?

- **Zero-Plaintext Architecture:** End-to-end encrypted messaging (`CryptoProvider` Double Ratchet + AES-256-GCM), encrypted SQLCipher Room cache, Android Keystore keys, and SFrame-encrypted LiveKit calls.
- **Phone Number Never Exposed:** Connect via your unique **`bID_`** handle, scannable QR code, or shareable **B-Card** while keeping phone discovery opt-in and Ghost Mode one tap away.
- **Unique Signature Features:**
  - **Blink Reactions:** Double-tap any bubble for a turquoise pulse wave.
  - **Flash View-Once:** 5-second circular countdown media auto-destruction.
  - **Panic Triple-Tap:** Triple-tap the Blik wordmark for a 3-second cancelable cryptographic wipe.
  - **Blik Alerts & B-Moments:** Verified encrypted channel broadcasts and 24-hour stories.
  - **4 Switchable App Icons & 10 Languages:** Live icon switching (`White`, `Black`, `Turquoise`, `Outline`) and instant in-app switching across EN, RU, DE, ES, FR, ZH, AR, TR, UK, and KK.

---

## Visual Showcase

| Light Theme (Chats & B-Moments) | Dark Theme (E2EE Conversation) | Attach Sheet & Flash | B-Card & Profile QR |
| :---: | :---: | :---: | :---: |
| Turquoise `#00C9B7` on `#FFFFFF` | Deep `#0A0A0A` OLED Surface | 10-item Grid + Waveforms | Shareable PNG Card + `bID_` |

---

## Quick Start

### Download Pre-built Android APK

[**Download Latest APK (`blik-universal.apk`)**](https://github.com/blik-app/blik/releases/latest)

```bash
adb install blik-0.1.0-universal.apk
```

Verify checksums against `SHA256SUMS.txt` attached to every GitHub Release.

### Build From Source (Android)

- **Requirements:** JDK 21, Android Studio Ladybug+, Android SDK 36.1 (`compileSdk = 36`, `minSdk = 26`).

```bash
# Run unit tests
gradle :core:crypto:testDebugUnitTest :app:testDebugUnitTest

# Build debug APK
gradle :app:assembleDebug

# Build signed release APK + AAB (requires keystore env vars)
gradle :app:assembleRelease :app:bundleRelease -PenableMinify=true -PenableAbiSplits=true
```

### Run Backend Locally (Docker Compose)

```bash
cp backend/.env.example backend/.env
docker compose up -d --build
```

---

## Architecture Overview

```mermaid
flowchart LR
    Android["Blik Android App<br/>Kotlin + Compose + SQLCipher<br/>CryptoProvider (Double Ratchet)"]
    Edge["HTTPS + Cert Pinning / WSS"]
    Go["blik-server (Go)<br/>Auth · Messages · Media · Calls"]
    PG[("PostgreSQL 16<br/>Ciphertexts Only")]
    Redis[("Redis 7<br/>Presence · Rate Limits")]
    S3[("S3 / MinIO<br/>Encrypted Media Blobs")]
    LiveKit["LiveKit SFU + coturn<br/>SFrame E2EE Calls"]

    Android --> Edge --> Go
    Go --> PG
    Go --> Redis
    Android -->|Presigned AES-256-GCM| S3
    Android <-->|WebRTC + SFrame| LiveKit
```

---

## Security & Privacy

Blik strips PII from server logs, enforces `FLAG_SECURE` in chats, pins TLS certificates, excludes all secrets from Android cloud backups, and never embeds ad SDKs or trackers.

- [Threat Model](docs/THREAT_MODEL.md)
- [Security Architecture](docs/SECURITY.md)
- [Privacy & Data Minimization](docs/PRIVACY.md)
- [Vulnerability Disclosure (`SECURITY.md`)](SECURITY.md)
- [Deployment & Keystore Guide](docs/DEPLOYMENT.md)

---

## Contributing & Community

Contributions are welcome! Please read our [Contributing Guide](docs/CONTRIBUTING.md) and [Code of Conduct](docs/CODE_OF_CONDUCT.md) before opening a Pull Request.

---

## License

Blik is free software licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)** — see [`LICENSE`](LICENSE).
