# Security Architecture

## Cryptographic Guarantees

- **End-to-End Encryption**: Every 1:1 message is encrypted client-side via `CryptoProvider` (`AES/GCM/NoPadding` 256-bit with per-message chain-ratcheted keys and AAD binding `blik:v1:<peerId>:<counter>`).
- **Encrypted Media**: Files, voice notes, round videos, Flash media, and B-Moments are encrypted locally with a fresh random 256-bit file key + 96-bit IV prior to S3 presigned `PUT`. Keys travel strictly inside the E2EE envelope.
- **At-Rest Protection**:
  - Local Room SQLite database encrypted with **SQLCipher** (`SupportOpenHelperFactory`) using a Keystore-backed passphrase.
  - Session tokens, keys, and PIN/lock hashes stored in `EncryptedSharedPreferences` backed by `MasterKey` (AES256-GCM / Keystore).
  - Android Auto Backup and D2D transfer rules explicitly exclude secrets and encrypted databases (`backup_rules.xml`, `data_extraction_rules.xml`).
- **Transport Hardening**: `network_security_config.xml` disables cleartext HTTP in production and pins SPKI hashes for `api.blik.app`.
- **Screen Capture Defense**: Chat conversations apply `WindowManager.LayoutParams.FLAG_SECURE` when Screenshot Blocking is enabled (default ON).
- **Panic Wipe**: Triple-tapping the Blik wordmark triggers a 3-second cancelable countdown that executes `DELETE /v1/auth/account`, zeroes local Keystore/prefs/SQLCipher DB, and returns to fresh onboarding.
