# Threat Model

## Protected Assets

1. Message confidentiality & forward secrecy across device compromise.
2. Phone-number unlinkability from public `bID` profiles.
3. Local database and media confidentiality on lost/stolen devices.
4. Call audio/video streams against SFU eavesdropping (SFrame E2EE).

## Threat Vectors & Mitigations

| Threat | Mitigation |
| --- | --- |
| Passive network / TLS MITM | TLS 1.3 + SPKI certificate pinning (`network_security_config.xml`) |
| Server database breach | Server holds only `phone_hash`, public pre-keys, and AES-GCM ciphertext envelopes |
| Physical device seizure | Biometric/PIN lock, `FLAG_SECURE`, SQLCipher DB, Keystore-backed keys, Panic Triple-Tap wipe |
| SMS OTP brute force / flooding | Redis rate limiting (3/10m per phone, 10/hr per IP) + 5-min OTP expiry |
| Screen recording / shoulder surfing | `FLAG_SECURE` in chat screen, Flash view-once 5-second auto-destruct |
| Rooted / tampered binary | `SecurityIntegrity` heuristic check warns user non-destructively |

## Residual Risks

- A compromised OS kernel or hardware keylogger on a rooted device can capture UI input before encryption.
- Push notification metadata (timestamp & recipient device token) is visible to FCM transport while payload remains encrypted.
