# Privacy Policy & Data Minimization

Blik is engineered so the service operator **cannot read your messages or build a social graph**.

## What Stays on Your Device

- All plaintext messages, attachments, voice recordings, and contacts.
- Double Ratchet session state and long-term private keys (Android Keystore + `EncryptedSharedPreferences`).
- Local SQLCipher database.

## What Touch the Server

- **Phone Number**: Converted immediately into a salted SHA-256 discovery hash (`phone_hash`). Contact sync is **opt-in** and off by default (`allowPhoneSearch = false`).
- **bID Handle**: Public unique handle (`bID_<name>`) so you can share a QR code / B-Card without ever exposing your phone number.
- **Ciphertext Envelopes**: Opaque Base64 payload + ratchet header stored only until delivery or message expiration.
- **Logs**: HTTP logs scrub phone numbers and plaintext, hashing client IPs before storage.
- **Telemetry**: Zero third-party ad SDKs or trackers (`dependenciesInfo.includeInApk = false`).
