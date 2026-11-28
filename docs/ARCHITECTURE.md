# Blik Architecture

Blik pairs a native Kotlin + Jetpack Compose Android client with a modular-monolith Go backend designed around **zero-plaintext server storage**.

## System Topology

```mermaid
flowchart LR
    Client["Android Client<br/>Kotlin + Compose + SQLCipher<br/>CryptoProvider (X3DH + Double Ratchet)"]
    CDN["Edge WAF / TLS 1.3"]
    API["blik-server (Go)<br/>REST + WebSocket Hub"]
    PG[("PostgreSQL 16<br/>Ciphertexts & Pre-Keys")]
    Redis[("Redis 7<br/>Presence & Rate Limits")]
    S3[("S3 / MinIO<br/>AES-256-GCM Media Blobs")]
    LK["LiveKit SFU + coturn<br/>SFrame E2EE Calls"]

    Client -->|HTTPS + Cert Pinning| CDN --> API
    Client <-->|WSS Heartbeat 30s| API
    API --> PG
    API --> Redis
    Client -->|Presigned PUT/GET| S3
    Client <-->|WebRTC + SFrame| LK
```

## Android Multi-Module Layout

| Module | Responsibility |
| --- | --- |
| `:app` | `MainActivity`, navigation graph, WorkManager disappearing message sweeper, adaptive launcher icon + aliases |
| `:core:ui` | Fixed turquoise/black/white/gray M3 theme, `Inter` font, `BlikLogoMark`, 10-language `strings.xml` |
| `:core:crypto` | `CryptoProvider` (Double Ratchet + AES-256-GCM), `SecureTokenStore`, `SecurityIntegrity` |
| `:core:network` | Retrofit + OkHttp cert pinner, Ktor WebSocket client, `HybridMessageTransport` |
| `:core:data` | SQLCipher-encrypted Room database, `BlikPreferencesStore` (DataStore), repositories |
| `:feature:auth` | 5-step onboarding: Language -> Phone (+7 default) -> OTP -> Profile + bID |
| `:feature:chats` | Chat list, Blink Alerts channel, B-Moments, Attach sheet, Chat detail & Flash view-once |
| `:feature:people` | Opt-in PSI contact discovery, bID search, Ghost Mode |
| `:feature:settings` | Animated appearance, 4-variant launcher icon switcher, 10 languages, Panic Wipe, PIN |
| `:feature:profile` | QR code + B-Card export/share, inline edit, account deletion |
| `:feature:calls` | Voice/video/group call grid, CameraX PiP, blur toggle, SFrame E2EE badge |

## Swap-In Paths

- **`MessageTransport`** (`core:network`): `HybridMessageTransport` falls back gracefully offline and switches transparently to live `BlikApiService` + `BlikWebSocketClient` when `BLIK_API_BASE_URL` is reachable.
- **`CryptoProvider`** (`core:crypto`): Built on Keystore + Curve25519-compatible ratchet + AES-256-GCM; drop in `org.signal:libsignal-android` inside `BlikSignalCryptoProvider` without modifying any UI or repository module.
