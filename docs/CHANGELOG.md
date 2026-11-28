# Changelog

All notable changes to **Blik** are documented in this file.
The format follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning 2.0.0](https://semver.org/).

## [Unreleased]

## [0.1.0] - 2026-11-28

### Added
- Multi-module Jetpack Compose Android client (`app`, `core:*`, `feature:*`) with fixed Turquoise `#00C9B7` / Black / White / Gray theme and smooth animated transitions.
- Custom adaptive launcher icon with 4 live switchable `<activity-alias>` variants (`White`, `Black`, `Turquoise`, `Outline`) and monochrome icon support.
- Day-one localization across 10 languages: EN, RU, DE, ES, FR, ZH, AR, TR, UK, KK.
- 5-step onboarding with `+7` default country code, 240+ country picker, 6-box SMS OTP input, profile photo picker, and real-time `bID_` handle availability check.
- Zero-plaintext E2EE engine (`CryptoProvider` Double Ratchet + AES-256-GCM), Keystore + `EncryptedSharedPreferences`, SQLCipher Room DB, `FLAG_SECURE`, and Panic Triple-Tap wipe.
- Blink Alerts verified channel, 24h B-Moments, 10-item Attach sheet, AAC voice recorder + ExoPlayer 1x/1.5x/2x, Flash view-once 5-second countdown, and Voice/Video/Group Calls UI.
- Go modular-monolith backend (`blik-server`), PostgreSQL 16 migrations, Redis rate limiting, OpenAPI 3.1 spec, Docker Compose, Terraform, Helm, and automated GitHub Releases CI/CD.
